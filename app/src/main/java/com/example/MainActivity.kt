package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.security.configureAppCheck
import com.example.ui.ActivityMonitorScreen
import com.example.ui.BrowserScreen
import com.example.ui.ChatScreen
import com.example.ui.FileEditorScreen
import com.example.ui.MainDestination
import com.example.ui.ModelManagerScreen
import com.example.ui.NovaViewModel
import com.example.ui.SettingsScreen
import com.example.ui.TermuxSetupWizardScreen
import com.example.ui.WorkspaceDrawerContent
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val sharedText = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)
        } else {
            null
        }
        val sharedUri: Uri? = if (intent?.action == Intent.ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else {
            null
        }

        setContent {
            val novaViewModel: NovaViewModel = viewModel()
            val settings by novaViewModel.settingsState.collectAsState()

            LaunchedEffect(sharedText, sharedUri) {
                if (sharedText != null || sharedUri != null) {
                    novaViewModel.handleIncomingShareIntent(sharedText, sharedUri)
                }
            }

            NovaTheme(themeMode = settings.themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NovaCommandCenterApp(viewModel = novaViewModel)
                }
            }
        }
    }
}

@Composable
fun NovaCommandCenterApp(
    viewModel: NovaViewModel
) {
    val destination by viewModel.currentDestination.collectAsState()
    val toastMessage by viewModel.uiToastMessage.collectAsState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(3000)
            viewModel.clearToastMessage()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = destination == MainDestination.CHAT,
        drawerContent = {
            WorkspaceDrawerContent(
                viewModel = viewModel,
                onCloseDrawer = {
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (destination) {
                MainDestination.CHAT -> ChatScreen(
                    viewModel = viewModel,
                    onOpenWorkspaceDrawer = {
                        viewModel.refreshTermuxStatus()
                        scope.launch { drawerState.open() }
                    }
                )
                MainDestination.BROWSER -> BrowserScreen(
                    viewModel = viewModel,
                    onOpenWorkspaceDrawer = {
                        scope.launch { drawerState.open() }
                    }
                )
                MainDestination.FILE_EDITOR -> FileEditorScreen(
                    viewModel = viewModel
                )
                MainDestination.MODEL_MANAGER -> ModelManagerScreen(
                    viewModel = viewModel
                )
                MainDestination.ACTIVITY_MONITOR -> ActivityMonitorScreen(
                    viewModel = viewModel
                )
                MainDestination.TERMUX_WIZARD -> TermuxSetupWizardScreen(
                    viewModel = viewModel
                )
                MainDestination.SETTINGS -> SettingsScreen(
                    viewModel = viewModel
                )
            }

            if (toastMessage != null) {
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 72.dp),
                    action = {
                        TextButton(onClick = { viewModel.clearToastMessage() }) {
                            Text("OK")
                        }
                    }
                ) {
                    Text(toastMessage ?: "")
                }
            }
        }
    }
}
