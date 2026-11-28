package com.example.ujian

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ExamViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ExamUiState())
    val uiState: StateFlow<ExamUiState> = _uiState.asStateFlow()

    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _uiState.update { it.copy(isOnline = true) }
        }

        override fun onLost(network: Network) {
            _uiState.update { it.copy(isOnline = checkCurrentConnectivity()) }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            val hasInternet =
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            _uiState.update { it.copy(isOnline = hasInternet) }
        }
    }

    init {
        _uiState.update { it.copy(isOnline = checkCurrentConnectivity()) }
        registerNetworkObserver()
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkObserver() {
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, networkCallback)
        }
    }

    fun onPageStarted(url: String?, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                isLoading = true,
                progress = 10,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                errorState = null
            )
        }
    }

    fun onPageFinished(url: String?, title: String?, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                pageTitle = title?.takeIf { it.isNotBlank() } ?: state.pageTitle,
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
    }

    fun onProgressChanged(newProgress: Int) {
        _uiState.update { state ->
            state.copy(
                progress = newProgress.coerceIn(0, 100),
                isLoading = newProgress < 100
            )
        }
    }

    fun onTitleReceived(title: String?) {
        val clean = title?.trim().orEmpty()
        if (clean.isNotEmpty() && !clean.startsWith("http", ignoreCase = true)) {
            _uiState.update { it.copy(pageTitle = clean) }
        }
    }

    fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update {
            it.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }

    fun onNetworkError(description: String) {
        _uiState.update {
            it.copy(
                isLoading = false,
                progress = 0,
                errorState = ExamErrorState.NetworkError(description)
            )
        }
    }

    fun onSslError() {
        _uiState.update {
            it.copy(
                isLoading = false,
                progress = 0,
                errorState = ExamErrorState.SslError
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorState = null) }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun setFullscreen(enabled: Boolean) {
        _uiState.update { it.copy(isFullscreen = enabled) }
    }

    fun showJsDialog(dialogState: JsDialogState) {
        // Ensure any dangling JS dialog is cancelled before replacing
        val existing = _uiState.value.jsDialogState
        resolveJsDialogCancel(existing)
        _uiState.update { it.copy(jsDialogState = dialogState) }
    }

    fun confirmJsDialog(promptInput: String = "") {
        val current = _uiState.value.jsDialogState
        when (current) {
            is JsDialogState.Alert -> current.result.confirm()
            is JsDialogState.Confirm -> current.result.confirm()
            is JsDialogState.Prompt -> current.result.confirm(promptInput)
            null -> Unit
        }
        _uiState.update { it.copy(jsDialogState = null) }
    }

    fun dismissJsDialog() {
        val current = _uiState.value.jsDialogState
        resolveJsDialogCancel(current)
        _uiState.update { it.copy(jsDialogState = null) }
    }

    private fun resolveJsDialogCancel(dialogState: JsDialogState?) {
        when (dialogState) {
            is JsDialogState.Alert -> dialogState.result.confirm()
            is JsDialogState.Confirm -> dialogState.result.cancel()
            is JsDialogState.Prompt -> dialogState.result.cancel()
            null -> Unit
        }
    }

    fun requestExitDialog() {
        _uiState.update { it.copy(showExitDialog = true) }
    }

    fun dismissExitDialog() {
        _uiState.update { it.copy(showExitDialog = false) }
    }

    fun requestHomeConfirmDialog() {
        _uiState.update { it.copy(showHomeConfirmDialog = true) }
    }

    fun dismissHomeConfirmDialog() {
        _uiState.update { it.copy(showHomeConfirmDialog = false) }
    }

    fun openInfoSheet() {
        _uiState.update { it.copy(showInfoSheet = true) }
    }

    fun closeInfoSheet() {
        _uiState.update { it.copy(showInfoSheet = false) }
    }

    override fun onCleared() {
        super.onCleared()
        resolveJsDialogCancel(_uiState.value.jsDialogState)
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        }
    }
}
