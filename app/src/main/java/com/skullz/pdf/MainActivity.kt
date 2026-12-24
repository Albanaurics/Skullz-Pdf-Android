package com.skullz.pdf

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.skullz.pdf.ui.ReaderViewModel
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
                // Some providers don't allow persistable permissions; still open via cache copy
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
                    if (uiState.isDocumentOpen || uiState.isOpening) {
                        ReaderScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onPickFile = { launchFilePicker() },
                            onCloseDocument = { viewModel.closeDocument() }
                        )
                    } else {
                        HomeScreen(
                            recentDocuments = uiState.recentDocuments,
                            errorMessage = uiState.errorMessage,
                            onDismissError = { viewModel.clearError() },
                            onPickFile = { launchFilePicker() },
                            onOpenRecent = { doc ->
                                val uri = Uri.parse(doc.uriString)
                                viewModel.openDocument(uri, doc.displayName)
                            },
                            onRemoveRecent = { doc ->
                                viewModel.removeRecent(doc.uriString)
                            }
                        )
                    }
                }
            }
        }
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
