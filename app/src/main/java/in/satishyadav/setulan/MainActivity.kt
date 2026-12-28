package `in`.satishyadav.setulan

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.satishyadav.setulan.ui.SetuLanViewModel
import `in`.satishyadav.setulan.ui.screens.MainScreen
import `in`.satishyadav.setulan.ui.theme.SetuLanTheme
import `in`.satishyadav.setulan.ui.theme.resolveIsDark
import kotlinx.coroutines.delay
import java.time.LocalTime

class MainActivity : ComponentActivity() {

    private val viewModel: SetuLanViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Handle cold-start share-sheet launches (ACTION_SEND / ACTION_SEND_MULTIPLE)
        viewModel.handleIncomingShareIntent(intent)

        setContent {
            val themePreferences by viewModel.themePreferences.collectAsStateWithLifecycle()
            val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
            val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
            val pendingMessage by viewModel.uiMessage.collectAsStateWithLifecycle()

            // Refresh Auto Day/Night clock every 60 seconds (6 AM–6 PM Day, 6 PM–6 AM Night)
            var currentLocalTime by remember { mutableStateOf(LocalTime.now()) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000L)
                    currentLocalTime = LocalTime.now()
                }
            }

            val isDark = resolveIsDark(
                mode = themePreferences.dayNightMode,
                now = currentLocalTime
            )

            SetuLanTheme(
                palette = themePreferences.palette,
                isDark = isDark
            ) {
                MainScreen(
                    sessionState = sessionState,
                    selectedTab = selectedTab,
                    themePreferences = themePreferences,
                    isDark = isDark,
                    pendingMessage = pendingMessage,
                    onSelectTab = viewModel::selectTab,
                    onToggleDayNight = viewModel::toggleDayNight,
                    onSelectPalette = viewModel::selectPalette,
                    onSelectDayNightMode = viewModel::selectDayNightMode,
                    onToggleSharing = viewModel::toggleSharing,
                    onStopSession = viewModel::stopSessionImmediately,
                    onRefreshPin = viewModel::refreshPin,
                    onNearbyDeviceClick = viewModel::openPairingDialog,
                    onDismissPairingDialog = viewModel::dismissPairingDialog,
                    onSubmitPairingPin = viewModel::submitPairingPin,
                    onRefreshPeerFiles = viewModel::refreshPairedPeerFiles,
                    onDisconnectPeer = viewModel::disconnectPairedPeer,
                    onDownloadFromPeer = viewModel::downloadFromPairedPeer,
                    onAddDocumentUris = viewModel::addDocumentUris,
                    onAddFolderUri = viewModel::addFolderUri,
                    onRemoveSharedItem = viewModel::removeSharedItem,
                    onCancelTransfer = viewModel::cancelTransfer,
                    onRefreshReceived = viewModel::refreshReceivedFiles,
                    onClearHistoryListOnly = viewModel::clearReceivedHistoryListOnly,
                    onDeleteReceivedFile = viewModel::deleteReceivedFile,
                    onDeleteAllReceivedFiles = viewModel::deleteAllReceivedFiles,
                    onConsumeMessage = viewModel::consumeUiMessage
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshReceivedFiles()
    }
}
