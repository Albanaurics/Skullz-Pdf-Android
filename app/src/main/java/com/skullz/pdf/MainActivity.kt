package com.skullz.pdf

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.skullz.pdf.ui.ReaderViewModel
import com.skullz.pdf.ui.components.HomeSettingsSheet
import com.skullz.pdf.ui.screens.HomeScreen
import com.skullz.pdf.ui.screens.ReaderScreen
import com.skullz.pdf.ui.theme.SkullzColors
import com.skullz.pdf.ui.theme.SkullzPdfTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ReaderViewModel by viewModels()

    private val openPdfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            val name = resolveDisplayName(uri)
            viewModel.openDocument(uri, name)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        handleIncomingIntent(intent)

        setContent {
            SkullzPdfTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = SkullzColors.Background
                ) {
                    val uiState by viewModel.uiState.collectAsState()

                    LaunchedEffect(uiState.isDocumentOpen, uiState.settings.keepScreenOn) {
                        if (uiState.isDocumentOpen && uiState.settings.keepScreenOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }

                    LaunchedEffect(uiState.isDocumentOpen, uiState.settings.landscapeMode) {
                        requestedOrientation = when {
                            !uiState.isDocumentOpen -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            uiState.settings.landscapeMode -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                    }

                    if (uiState.isDocumentOpen || uiState.isOpening) {
                        ReaderScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onPickFile = { launchFilePicker() },
                            onCloseDocument = { viewModel.closeDocument() }
                        )
                    } else {
                        var showHomeSettings by remember { mutableStateOf(false) }

                        HomeScreen(
                            recentDocuments = uiState.recentDocuments,
                            errorMessage = uiState.errorMessage,
                            onDismissError = { viewModel.clearError() },
                            onPickFile = { launchFilePicker() },
                            onOpenSettings = { showHomeSettings = true },
                            onOpenRecent = { doc ->
                                val uri = Uri.parse(doc.uriString)
                                viewModel.openDocument(uri, doc.displayName)
                            },
                            onRemoveRecent = { doc ->
                                viewModel.removeRecent(doc.uriString)
                            }
                        )

                        if (showHomeSettings) {
                            HomeSettingsSheet(
                                settings = uiState.settings,
                                onToggleDefaultRecolor = { viewModel.toggleDefaultRecolor() },
                                onApplyPreset = { viewModel.applyRecolorPreset(it) },
                                onSetReadingMode = { viewModel.setReadingMode(it) },
                                onSetPageTurnAnim = { viewModel.setPageTurnAnimation(it) },
                                onToggleAutoCrop = { viewModel.toggleAutoCropMargins() },
                                onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
                                onToggleTapZones = { viewModel.toggleTapZones() },
                                onToggleVolumeKeys = { viewModel.toggleVolumeKeyPageTurn() },
                                onToggleLandscape = { viewModel.toggleLandscapeMode() },
                                onClearRecents = { viewModel.clearAllRecents() },
                                onDismiss = { showHomeSettings = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.isDocumentOpen && state.settings.volumeKeyPageTurn && !state.isSearchActive) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    viewModel.requestPageStep(1)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    viewModel.requestPageStep(-1)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        viewModel.persistCurrentPosition()
    }

    private fun launchFilePicker() {
        openPdfLauncher.launch(arrayOf("application/pdf"))
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            val name = resolveDisplayName(uri)
            viewModel.openDocument(uri, name)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Document.pdf"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Document.pdf"
        }
    }
}
