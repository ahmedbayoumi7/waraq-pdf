package app.waraq.pdf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import app.waraq.pdf.platform.EngineBridge
import app.waraq.pdf.ui.layout.AdaptiveScaffold
import app.waraq.pdf.ui.layout.WaraqDestination
import app.waraq.pdf.ui.layout.nextLayoutMode
import app.waraq.pdf.ui.screens.HomeScreen
import app.waraq.pdf.ui.screens.OrganizeScreen
import app.waraq.pdf.ui.screens.ReaderScreen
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

                // SAF document picker launcher for PDFs (no broad storage permission required).
                val openPdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        selectedDocumentUri = uri.toString()
                        currentDestination = WaraqDestination.READER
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
                            selectedDocumentUri = selectedDocumentUri,
                            onOpenPdfClick = launchPdfPicker,
                        )
                        WaraqDestination.TOOLS -> ToolsScreen()
                        WaraqDestination.ORGANIZE -> OrganizeScreen()
                    }
                }
            }
        }
    }
}
