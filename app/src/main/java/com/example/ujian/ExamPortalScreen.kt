package com.example.ujian

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamPortalScreen(
    onExitApp: () -> Unit,
    viewModel: ExamViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var webView by remember { mutableStateOf<WebView?>(null) }
    val savedWebViewBundle = rememberSaveable { Bundle() }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    // Intercept system back button cleanly
    BackHandler {
        val currentWebView = webView
        when {
            uiState.showInfoSheet -> viewModel.closeInfoSheet()
            uiState.showHomeConfirmDialog -> viewModel.dismissHomeConfirmDialog()
            uiState.showExitDialog -> viewModel.dismissExitDialog()
            currentWebView != null && currentWebView.canGoBack() -> {
                currentWebView.goBack()
            }
            uiState.isFullscreen -> {
                viewModel.setFullscreen(false)
            }
            else -> {
                viewModel.requestExitDialog()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            webView?.let { wv ->
                wv.saveState(savedWebViewBundle)
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Collapsible Exam Header Toolbar
        AnimatedVisibility(
            visible = !uiState.isFullscreen,
            enter = expandVertically(animationSpec = spring()) + fadeIn(),
            exit = shrinkVertically(animationSpec = spring()) + fadeOut()
        ) {
            ExamTopBar(
                uiState = uiState,
                onBack = { webView?.takeIf { it.canGoBack() }?.goBack() },
                onForward = { webView?.takeIf { it.canGoForward() }?.goForward() },
                onRefreshOrStop = {
                    val wv = webView ?: return@ExamTopBar
                    if (uiState.isLoading) {
                        wv.stopLoading()
                    } else {
                        viewModel.clearError()
                        wv.reload()
                    }
                },
                onHome = { viewModel.requestHomeConfirmDialog() },
                onToggleFullscreen = { viewModel.toggleFullscreen() },
                onOpenInfo = { viewModel.openInfoSheet() }
            )
        }

        // Smooth Page Load Progress Indicator
        val animatedProgress by animateFloatAsState(
            targetValue = uiState.progress / 100f,
            label = "exam_load_progress"
        )
        AnimatedVisibility(visible = uiState.isLoading) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            )
        }

        // Offline Warning Banner
        AnimatedVisibility(
            visible = !uiState.isOnline,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.offline_banner_text),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Main WebView Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .let { mod ->
                    if (uiState.isFullscreen) mod.statusBarsPadding() else mod
                }
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    createConfiguredWebView(
                        context = ctx,
                        initialUrl = uiState.initialUrl,
                        savedState = savedWebViewBundle,
                        onPageStarted = { url, back, fwd ->
                            viewModel.onPageStarted(url, back, fwd)
                        },
                        onPageFinished = { url, title, back, fwd ->
                            viewModel.onPageFinished(url, title, back, fwd)
                        },
                        onProgressChanged = { progress ->
                            viewModel.onProgressChanged(progress)
                        },
                        onTitleReceived = { title ->
                            viewModel.onTitleReceived(title)
                        },
                        onNavigationChanged = { back, fwd ->
                            viewModel.onNavigationStateChanged(back, fwd)
                        },
                        onNetworkError = { message ->
                            viewModel.onNetworkError(message)
                        },
                        onSslError = {
                            viewModel.onSslError()
                        },
                        onJsAlert = { message, result ->
                            viewModel.showJsDialog(JsDialogState.Alert(message, result))
                        },
                        onJsConfirm = { message, result ->
                            viewModel.showJsDialog(JsDialogState.Confirm(message, result))
                        },
                        onJsPrompt = { message, defaultVal, result ->
                            viewModel.showJsDialog(JsDialogState.Prompt(message, defaultVal, result))
                        },
                        onFileChooser = { callback, acceptTypes ->
                            pendingFileCallback?.onReceiveValue(null)
                            pendingFileCallback = callback
                            val mimeTypes = acceptTypes
                                ?.filter { it.isNotBlank() }
                                ?.takeIf { it.isNotEmpty() }
                                ?.toTypedArray()
                                ?: arrayOf("*/*")
                            filePickerLauncher.launch(mimeTypes)
                        },
                        onExternalUri = { uri ->
                            launchExternalUriSafely(ctx, uri)
                        }
                    ).also { createdWebView ->
                        webView = createdWebView
                    }
                }
            )

            // Error Recovery Overlay
            val error = uiState.errorState
            if (error != null) {
                ExamErrorOverlay(
                    errorState = error,
                    onRetry = {
                        viewModel.clearError()
                        webView?.reload()
                    },
                    onGoHome = {
                        viewModel.clearError()
                        webView?.loadUrl(ExamConstants.PORTAL_URL)
                    }
                )
            }

            // Floating Fullscreen Exit Pill when Mode Fokus is active
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.isFullscreen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Surface(
                    onClick = { viewModel.setFullscreen(false) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("exit_fullscreen_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = stringResource(R.string.cd_fullscreen_exit),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.fullscreen_exit_pill),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }

    // JavaScript Alert / Confirm / Prompt Dialog
    uiState.jsDialogState?.let { dialogState ->
        JsPortalDialog(
            dialogState = dialogState,
            onConfirm = { input -> viewModel.confirmJsDialog(input) },
            onDismiss = { viewModel.dismissJsDialog() }
        )
    }

    // Confirm Going Back to Login Screen
    if (uiState.showHomeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissHomeConfirmDialog() },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(text = stringResource(R.string.home_dialog_title)) },
            text = { Text(text = stringResource(R.string.home_dialog_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissHomeConfirmDialog()
                        viewModel.clearError()
                        webView?.loadUrl(ExamConstants.PORTAL_URL)
                    },
                    modifier = Modifier.testTag("home_confirm_button")
                ) {
                    Text(stringResource(R.string.action_go_home))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissHomeConfirmDialog() },
                    modifier = Modifier.testTag("home_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Confirm App Exit
    if (uiState.showExitDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissExitDialog() },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(text = stringResource(R.string.exit_dialog_title)) },
            text = { Text(text = stringResource(R.string.exit_dialog_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissExitDialog()
                        onExitApp()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("exit_confirm_button")
                ) {
                    Text(stringResource(R.string.action_exit))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissExitDialog() },
                    modifier = Modifier.testTag("exit_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Portal Info & Utilities Bottom Sheet
    if (uiState.showInfoSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeInfoSheet() },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            PortalInfoSheetContent(
                uiState = uiState,
                onGoForward = {
                    viewModel.closeInfoSheet()
                    webView?.takeIf { it.canGoForward() }?.goForward()
                },
                onGoHome = {
                    viewModel.closeInfoSheet()
                    viewModel.requestHomeConfirmDialog()
                },
                onClearCacheAndReload = {
                    viewModel.closeInfoSheet()
                    viewModel.clearError()
                    webView?.apply {
                        clearCache(true)
                        loadUrl(ExamConstants.PORTAL_URL)
                    }
                },
                onOpenExternalBrowser = {
                    viewModel.closeInfoSheet()
                    launchExternalUriSafely(context, Uri.parse(uiState.currentUrl))
                }
            )
        }
    }
}

@Composable
private fun ExamTopBar(
    uiState: ExamUiState,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefreshOrStop: () -> Unit,
    onHome: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenInfo: () -> Unit
) {
    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    val barContainerColor = if (isDark) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }
    val barContentColor = if (isDark) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    Surface(
        color = barContainerColor,
        contentColor = barContentColor,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            val showExtendedNav = maxWidth >= 520.dp

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // App Emblem + Title + Verified Host Pill
                Image(
                    painter = painterResource(id = R.drawable.img_ujian_icon_1795878316362),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = barContentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(
                                if (uiState.isSecureHttps) R.string.cd_secure_connection
                                else R.string.cd_insecure_connection
                            ),
                            tint = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = ExamConstants.PORTAL_HOST,
                            style = MaterialTheme.typography.labelSmall,
                            color = barContentColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onBack,
                    enabled = uiState.canGoBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("nav_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_nav_back)
                    )
                }

                if (showExtendedNav) {
                    IconButton(
                        onClick = onForward,
                        enabled = uiState.canGoForward,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("nav_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.cd_nav_forward)
                        )
                    }
                }

                IconButton(
                    onClick = onRefreshOrStop,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                        contentDescription = stringResource(
                            if (uiState.isLoading) R.string.cd_stop_loading else R.string.cd_refresh
                        )
                    )
                }

                if (showExtendedNav) {
                    IconButton(
                        onClick = onHome,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = stringResource(R.string.cd_home)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("fullscreen_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = stringResource(R.string.cd_fullscreen_enter)
                    )
                }

                IconButton(
                    onClick = onOpenInfo,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("portal_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.cd_portal_info)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamErrorOverlay(
    errorState: ExamErrorState,
    onRetry: () -> Unit,
    onGoHome: () -> Unit
) {
    val title = when (errorState) {
        is ExamErrorState.NetworkError -> stringResource(R.string.error_title_network)
        ExamErrorState.SslError -> stringResource(R.string.error_title_ssl)
    }
    val description = when (errorState) {
        is ExamErrorState.NetworkError -> errorState.message
        ExamErrorState.SslError -> stringResource(R.string.error_desc_ssl)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onGoHome,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("error_home_button")
                    ) {
                        Text(stringResource(R.string.action_back_to_login))
                    }

                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("retry_button")
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun JsPortalDialog(
    dialogState: JsDialogState,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var promptText by remember(dialogState) {
        mutableStateOf(
            if (dialogState is JsDialogState.Prompt) dialogState.defaultValue else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val message = when (dialogState) {
                    is JsDialogState.Alert -> dialogState.message
                    is JsDialogState.Confirm -> dialogState.message
                    is JsDialogState.Prompt -> dialogState.message
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge
                )
                if (dialogState is JsDialogState.Prompt) {
                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(promptText) },
                modifier = Modifier.testTag("js_dialog_confirm_button")
            ) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = if (dialogState !is JsDialogState.Alert) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("js_dialog_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        } else {
            null
        }
    )
}

@Composable
private fun PortalInfoSheetContent(
    uiState: ExamUiState,
    onGoForward: () -> Unit,
    onGoHome: () -> Unit,
    onClearCacheAndReload: () -> Unit,
    onOpenExternalBrowser: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_ujian_icon_1795878316362),
                contentDescription = stringResource(R.string.cd_app_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column {
                Text(
                    text = stringResource(R.string.info_sheet_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.portal_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider()

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.info_address_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = uiState.initialUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.isOnline) Icons.Rounded.CheckCircle else Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = if (uiState.isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.info_status_label)}: ${
                            stringResource(
                                if (uiState.isOnline) R.string.info_status_online
                                else R.string.info_status_offline
                            )
                        }",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onGoForward,
                enabled = uiState.canGoForward,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("sheet_forward_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_forward),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onGoHome,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("sheet_home_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_go_home),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onClearCacheAndReload,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("clear_cache_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.info_clear_cache),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onOpenExternalBrowser,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_external_browser_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.info_open_browser),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(
    context: android.content.Context,
    initialUrl: String,
    savedState: Bundle,
    onPageStarted: (String?, Boolean, Boolean) -> Unit,
    onPageFinished: (String?, String?, Boolean, Boolean) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onTitleReceived: (String?) -> Unit,
    onNavigationChanged: (Boolean, Boolean) -> Unit,
    onNetworkError: (String) -> Unit,
    onSslError: () -> Unit,
    onJsAlert: (String, JsResult) -> Unit,
    onJsConfirm: (String, JsResult) -> Unit,
    onJsPrompt: (String, String, JsPromptResult) -> Unit,
    onFileChooser: (ValueCallback<Array<Uri>>, Array<String>?) -> Unit,
    onExternalUri: (Uri) -> Unit
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        keepScreenOn = true
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = false

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(this, true)

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                    return false
                }
                onExternalUri(uri)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                onPageStarted(url, view.canGoBack(), view.canGoForward())
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                onPageFinished(url, view.title, view.canGoBack(), view.canGoForward())
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                onNavigationChanged(view.canGoBack(), view.canGoForward())
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                super.onReceivedError(view, request, error)
                if (request.isForMainFrame) {
                    val desc = error.description?.toString()?.takeIf { it.isNotBlank() }
                        ?: "Tidak dapat terhubung ke server ujian (${error.errorCode})."
                    onNetworkError(desc)
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError
            ) {
                handler.cancel()
                onSslError()
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onProgressChanged(newProgress)
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                super.onReceivedTitle(view, title)
                onTitleReceived(title)
            }

            override fun onJsAlert(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult
            ): Boolean {
                onJsAlert(message.orEmpty(), result)
                return true
            }

            override fun onJsConfirm(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult
            ): Boolean {
                onJsConfirm(message.orEmpty(), result)
                return true
            }

            override fun onJsPrompt(
                view: WebView,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult
            ): Boolean {
                onJsPrompt(message.orEmpty(), defaultValue.orEmpty(), result)
                return true
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                onFileChooser(filePathCallback, fileChooserParams?.acceptTypes)
                return true
            }
        }

        setDownloadListener { url, _, _, _, _ ->
            runCatching { Uri.parse(url) }.getOrNull()?.let(onExternalUri)
        }

        if (!savedState.isEmpty) {
            restoreState(savedState)
        } else {
            loadUrl(initialUrl)
        }
    }
}

private fun launchExternalUriSafely(context: android.content.Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Ignore safely if no handler is installed on the device
    }
}
