package app.waraq.pdf

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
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
import app.waraq.pdf.platform.PdfOperations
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
                var isBusy by remember { mutableStateOf(false) }

                // Pending bytes queued for SAF CreateDocument save dialogs.
                var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }

                DisposableEffect(Unit) {
                    onDispose {
                        readerState.session?.close()
                    }
                }

                fun showToast(message: String) {
                    Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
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
                                readerState = ReaderUiState(needsPassword = true, wrongPassword = false)
                            }
                            OpenPdfResult.WrongPassword -> {
                                readerState = ReaderUiState(needsPassword = true, wrongPassword = true)
                            }
                            is OpenPdfResult.Failed -> {
                                readerState = ReaderUiState(errorMessage = result.message)
                            }
                        }
                    }
                }

                fun replaceSessionBytes(newBytes: ByteArray, name: String, uri: Uri, switchToReader: Boolean = false) {
                    scope.launch {
                        when (val res = DocumentSession.openFromBytes(newBytes, name, uri)) {
                            is OpenPdfResult.Opened -> {
                                readerState.session?.close()
                                readerState = ReaderUiState(session = res.session)
                                if (switchToReader) {
                                    currentDestination = WaraqDestination.READER
                                }
                            }
                            is OpenPdfResult.Failed -> showToast(getString(R.string.toast_op_failed, res.message))
                            else -> Unit
                        }
                    }
                }

                // SAF launchers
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

                val savePdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/pdf")
                ) { uri ->
                    val bytes = pendingSaveBytes
                    pendingSaveBytes = null
                    if (uri != null && bytes != null) {
                        scope.launch {
                            PdfOperations.writeUriBytes(applicationContext, uri, bytes)
                                .onSuccess { showToast(getString(R.string.toast_saved)) }
                                .onFailure { err ->
                                    showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                }
                        }
                    }
                }

                val savePngLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("image/png")
                ) { uri ->
                    val bytes = pendingSaveBytes
                    pendingSaveBytes = null
                    if (uri != null && bytes != null) {
                        scope.launch {
                            PdfOperations.writeUriBytes(applicationContext, uri, bytes)
                                .onSuccess { showToast(getString(R.string.toast_saved)) }
                                .onFailure { err ->
                                    showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                }
                        }
                    }
                }

                val saveTxtLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/plain")
                ) { uri ->
                    val bytes = pendingSaveBytes
                    pendingSaveBytes = null
                    if (uri != null && bytes != null) {
                        scope.launch {
                            PdfOperations.writeUriBytes(applicationContext, uri, bytes)
                                .onSuccess { showToast(getString(R.string.toast_saved)) }
                                .onFailure { err ->
                                    showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                }
                        }
                    }
                }

                val combinePdfsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        isBusy = true
                        scope.launch {
                            PdfOperations.combine(applicationContext, uris)
                                .onSuccess { merged ->
                                    pendingSaveBytes = merged
                                    savePdfLauncher.launch("combined.pdf")
                                }
                                .onFailure { err ->
                                    showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                }
                            isBusy = false
                        }
                    }
                }

                val imagesToPdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        isBusy = true
                        scope.launch {
                            PdfOperations.imagesToPdf(applicationContext, uris)
                                .onSuccess { created ->
                                    pendingSaveBytes = created
                                    savePdfLauncher.launch("images.pdf")
                                }
                                .onFailure { err ->
                                    showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                }
                            isBusy = false
                        }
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
                    val session = readerState.session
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
                        WaraqDestination.TOOLS -> ToolsScreen(
                            session = session,
                            isBusy = isBusy,
                            onCombinePdfsClick = {
                                combinePdfsLauncher.launch(arrayOf("application/pdf"))
                            },
                            onSplitPdfClick = { pagesPerFile ->
                                val s = session ?: return@ToolsScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.splitEvery(s.sourceBytes, pagesPerFile)
                                        .onSuccess { parts ->
                                            if (parts.isNotEmpty()) {
                                                showToast(getString(R.string.toast_split_done, parts.size))
                                                pendingSaveBytes = parts.first()
                                                savePdfLauncher.launch("part_1.pdf")
                                            }
                                        }
                                        .onFailure { err ->
                                            showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                        }
                                    isBusy = false
                                }
                            },
                            onImagesToPdfClick = {
                                imagesToPdfLauncher.launch(arrayOf("image/*"))
                            },
                            onTextToPdfSubmit = { title, text ->
                                isBusy = true
                                scope.launch {
                                    PdfOperations.textToPdf(title, text)
                                        .onSuccess { created ->
                                            pendingSaveBytes = created
                                            savePdfLauncher.launch("${title.take(24).ifBlank { "document" }}.pdf")
                                        }
                                        .onFailure { err ->
                                            showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                        }
                                    isBusy = false
                                }
                            },
                            onExportPagePngClick = {
                                val s = session ?: return@ToolsScreen
                                isBusy = true
                                scope.launch {
                                    val bmp = s.renderPageBitmap(pageIndex = 0, scale = 2.0f, preview = false)
                                    if (bmp != null) {
                                        pendingSaveBytes = PdfOperations.compressBitmapToPng(bmp)
                                        savePngLauncher.launch("${s.displayName.removeSuffix(".pdf")}_p1.png")
                                    } else {
                                        showToast(getString(R.string.toast_op_failed, "render failed"))
                                    }
                                    isBusy = false
                                }
                            },
                            onExportTextClick = {
                                val s = session ?: return@ToolsScreen
                                isBusy = true
                                scope.launch {
                                    val allText = s.extractAllText()
                                    pendingSaveBytes = allText.toByteArray(Charsets.UTF_8)
                                    saveTxtLauncher.launch("${s.displayName.removeSuffix(".pdf")}.txt")
                                    isBusy = false
                                }
                            },
                            onUpdateMetadataSubmit = { title, author, subject, keywords ->
                                val s = session ?: return@ToolsScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.updateMetadata(
                                        bytes = s.sourceBytes,
                                        title = title.ifBlank { null },
                                        author = author.ifBlank { null },
                                        subject = subject.ifBlank { null },
                                        keywords = keywords.ifBlank { null },
                                    ).onSuccess { updated ->
                                        replaceSessionBytes(updated, s.displayName, s.uri)
                                        pendingSaveBytes = updated
                                        savePdfLauncher.launch("updated_${s.displayName}")
                                    }.onFailure { err ->
                                        showToast(getString(R.string.toast_op_failed, err.message ?: "error"))
                                    }
                                    isBusy = false
                                }
                            },
                        )
                        WaraqDestination.ORGANIZE -> OrganizeScreen(
                            session = session,
                            isTablet = isTablet,
                            isBusy = isBusy,
                            onOpenPdfClick = launchPdfPicker,
                            onRotateSelected = { indices ->
                                val s = session ?: return@OrganizeScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.rotatePages(s.sourceBytes, indices, 90)
                                        .onSuccess { updated -> replaceSessionBytes(updated, s.displayName, s.uri) }
                                        .onFailure { err -> showToast(getString(R.string.toast_op_failed, err.message ?: "error")) }
                                    isBusy = false
                                }
                            },
                            onDeleteSelected = { indices ->
                                val s = session ?: return@OrganizeScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.deletePages(s.sourceBytes, indices)
                                        .onSuccess { updated -> replaceSessionBytes(updated, s.displayName, s.uri) }
                                        .onFailure { err -> showToast(getString(R.string.toast_op_failed, err.message ?: "error")) }
                                    isBusy = false
                                }
                            },
                            onMoveSelected = { indices, toIndex ->
                                val s = session ?: return@OrganizeScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.movePages(s.sourceBytes, indices, toIndex)
                                        .onSuccess { updated -> replaceSessionBytes(updated, s.displayName, s.uri) }
                                        .onFailure { err -> showToast(getString(R.string.toast_op_failed, err.message ?: "error")) }
                                    isBusy = false
                                }
                            },
                            onInsertBlankPage = { atIndex ->
                                val s = session ?: return@OrganizeScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.insertBlankPage(s.sourceBytes, atIndex)
                                        .onSuccess { updated -> replaceSessionBytes(updated, s.displayName, s.uri) }
                                        .onFailure { err -> showToast(getString(R.string.toast_op_failed, err.message ?: "error")) }
                                    isBusy = false
                                }
                            },
                            onExtractSelected = { indices ->
                                val s = session ?: return@OrganizeScreen
                                isBusy = true
                                scope.launch {
                                    PdfOperations.extractPages(s.sourceBytes, indices)
                                        .onSuccess { extracted ->
                                            pendingSaveBytes = extracted
                                            savePdfLauncher.launch("extracted_${s.displayName}")
                                        }
                                        .onFailure { err -> showToast(getString(R.string.toast_op_failed, err.message ?: "error")) }
                                    isBusy = false
                                }
                            },
                            onSaveAsClick = {
                                val s = session ?: return@OrganizeScreen
                                pendingSaveBytes = s.sourceBytes
                                savePdfLauncher.launch("edited_${s.displayName}")
                            },
                        )
                    }
                }
            }
        }
    }
}
