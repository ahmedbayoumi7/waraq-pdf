package app.waraq.pdf

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import app.waraq.pdf.data.LayoutMode
import app.waraq.pdf.data.LayoutPreferences
import app.waraq.pdf.data.resolveIsTablet
import app.waraq.pdf.platform.DocumentSession
import app.waraq.pdf.platform.EngineBridge
import app.waraq.pdf.platform.OpenPdfResult
import app.waraq.pdf.ui.layout.AdaptiveScaffold
import app.waraq.pdf.ui.layout.WaraqDestination
import app.waraq.pdf.ui.layout.nextLayoutMode
import app.waraq.pdf.ui.screens.HomeScreen
import app.waraq.pdf.ui.screens.OrganizeScreen
import app.waraq.pdf.ui.screens.ReaderScreen
import app.waraq.pdf.ui.screens.ReaderUiState
import app.waraq.pdf.ui.screens.ToolsScreen
import app.waraq.pdf.ui.theme.WaraqTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val layoutPreferences = LayoutPreferences(applicationContext)

        setContent {
            WaraqTheme {
                val scope = rememberCoroutineScope()
                val layoutMode by layoutPreferences.layoutModeFlow.collectAsState(
                    initial = LayoutMode.AUTO
                )
                val screenWidthDp = LocalConfiguration.current.screenWidthDp
                val isTablet = resolveIsTablet(mode = layoutMode, widthDp = screenWidthDp)

                val engineStatus = remember { EngineBridge.status() }
                var currentDestination by rememberSaveable {
                    mutableStateOf(WaraqDestination.HOME)
                }
                var selectedDocumentUri by rememberSaveable {
                    mutableStateOf<String?>(null)
                }
                var readerState by remember { mutableStateOf(ReaderUiState()) }

                // Ensure native PDF document resources are freed when the composition leaves.
                DisposableEffect(Unit) {
                    onDispose {
                        readerState.session?.close()
                    }
                }

                fun openDocument(uri: Uri, password: String? = null) {
                    currentDestination = WaraqDestination.READER
                    readerState = readerState.copy(
                        isLoading = true,
                        errorMessage = null,
                        wrongPassword = false,
                    )
                    scope.launch {
                        when (val result = DocumentSession.openFromUri(applicationContext, uri, password)) {
                            is OpenPdfResult.Opened -> {
                                readerState.session?.close()
                                readerState = ReaderUiState(session = result.session)
                            }
                            OpenPdfResult.NeedsPassword -> {
                                readerState = ReaderUiState(
                                    needsPassword = true,
                                    wrongPassword = false,
                                )
                            }
                            OpenPdfResult.WrongPassword -> {
                                readerState = ReaderUiState(
                                    needsPassword = true,
                                    wrongPassword = true,
                                )
                            }
                            is OpenPdfResult.Failed -> {
                                readerState = ReaderUiState(errorMessage = result.message)
                            }
                        }
                    }
                }

                // SAF document picker launcher for PDFs (no broad storage permission required).
                val openPdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        selectedDocumentUri = uri.toString()
                        openDocument(uri)
                    }
                }

                val launchPdfPicker: () -> Unit = {
                    openPdfLauncher.launch(arrayOf("application/pdf"))
                }

                AdaptiveScaffold(
                    currentDestination = currentDestination,
                    onDestinationSelected = { currentDestination = it },
                    layoutMode = layoutMode,
                    isTablet = isTablet,
                    onToggleLayoutMode = {
                        val nextMode = nextLayoutMode(layoutMode)
                        scope.launch { layoutPreferences.setLayoutMode(nextMode) }
                    },
                ) {
                    when (currentDestination) {
                        WaraqDestination.HOME -> HomeScreen(
                            selectedDocumentUri = selectedDocumentUri,
                            engineStatus = engineStatus,
                            onOpenPdfClick = launchPdfPicker,
                        )
                        WaraqDestination.READER -> ReaderScreen(
                            uiState = readerState,
                            isTablet = isTablet,
                            onOpenPdfClick = launchPdfPicker,
                            onSubmitPassword = { password ->
                                selectedDocumentUri?.let { raw ->
                                    openDocument(Uri.parse(raw), password = password)
                                }
                            },
                            onDismissPassword = {
                                readerState = ReaderUiState()
                            },
                        )
                        WaraqDestination.TOOLS -> ToolsScreen()
                        WaraqDestination.ORGANIZE -> OrganizeScreen()
                    }
                }
            }
        }
    }
}
