package com.example.ujian

import android.webkit.JsPromptResult
import android.webkit.JsResult

object ExamConstants {
    const val PORTAL_URL = "https://ujian.mtsn2kediri.web.id/siswa_login.php"
    const val PORTAL_HOST = "ujian.mtsn2kediri.web.id"
}

sealed interface ExamErrorState {
    data class NetworkError(val message: String) : ExamErrorState
    data object SslError : ExamErrorState
}

sealed interface JsDialogState {
    data class Alert(
        val message: String,
        val result: JsResult
    ) : JsDialogState

    data class Confirm(
        val message: String,
        val result: JsResult
    ) : JsDialogState

    data class Prompt(
        val message: String,
        val defaultValue: String,
        val result: JsPromptResult
    ) : JsDialogState
}

data class ExamUiState(
    val initialUrl: String = ExamConstants.PORTAL_URL,
    val currentUrl: String = ExamConstants.PORTAL_URL,
    val pageTitle: String = "UJIAN",
    val progress: Int = 0,
    val isLoading: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isFullscreen: Boolean = false,
    val isOnline: Boolean = true,
    val errorState: ExamErrorState? = null,
    val jsDialogState: JsDialogState? = null,
    val showExitDialog: Boolean = false,
    val showHomeConfirmDialog: Boolean = false,
    val showInfoSheet: Boolean = false
) {
    val isSecureHttps: Boolean
        get() = currentUrl.startsWith("https://", ignoreCase = true)
}
