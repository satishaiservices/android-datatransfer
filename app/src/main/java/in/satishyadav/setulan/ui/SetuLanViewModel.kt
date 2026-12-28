package `in`.satishyadav.setulan.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import `in`.satishyadav.setulan.SetuLanApplication
import `in`.satishyadav.setulan.data.model.DayNightMode
import `in`.satishyadav.setulan.data.model.MainTab
import `in`.satishyadav.setulan.data.model.NearbyDevice
import `in`.satishyadav.setulan.data.model.ReceivedFile
import `in`.satishyadav.setulan.data.model.RemoteSharedFile
import `in`.satishyadav.setulan.data.model.SessionUiState
import `in`.satishyadav.setulan.data.model.ThemePalette
import `in`.satishyadav.setulan.data.model.ThemePreferences
import `in`.satishyadav.setulan.data.repository.ThemePreferencesRepository
import `in`.satishyadav.setulan.ui.theme.resolveIsDark
import `in`.satishyadav.setulan.util.FileAllowList
import `in`.satishyadav.setulan.util.ShareIntentParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SetuLanViewModel(application: Application) : AndroidViewModel(application) {

    private val themeRepository = ThemePreferencesRepository(application)
    private val sessionController = (application as SetuLanApplication).sessionController

    val sessionState: StateFlow<SessionUiState> = sessionController.state

    private val _themePreferences = MutableStateFlow(themeRepository.load())
    val themePreferences: StateFlow<ThemePreferences> = _themePreferences.asStateFlow()

    private val _selectedTab = MutableStateFlow(MainTab.DOWNLOAD)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    init {
        viewModelScope.launch {
            sessionController.state.collect { state ->
                if (!state.statusMessage.isNullOrBlank()) {
                    _uiMessage.value = state.statusMessage
                    sessionController.clearStatusMessage()
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun toggleDayNight() {
        val current = _themePreferences.value
        val currentlyDark = resolveIsDark(current.dayNightMode)
        val nextMode = if (currentlyDark) DayNightMode.DAY else DayNightMode.NIGHT
        updateThemePreferences(current.copy(dayNightMode = nextMode))
    }

    fun selectPalette(palette: ThemePalette) {
        updateThemePreferences(_themePreferences.value.copy(palette = palette))
    }

    fun selectDayNightMode(mode: DayNightMode) {
        updateThemePreferences(_themePreferences.value.copy(dayNightMode = mode))
    }

    private fun updateThemePreferences(updated: ThemePreferences) {
        _themePreferences.value = updated
        themeRepository.save(updated)
    }

    fun toggleSharing() {
        sessionController.toggleSharing()
    }

    fun stopSessionImmediately() {
        sessionController.terminateSessionImmediately()
    }

    fun refreshPin() {
        sessionController.refreshPin()
    }

    fun openPairingDialog(device: NearbyDevice) {
        sessionController.openPairingDialog(device)
    }

    fun dismissPairingDialog() {
        sessionController.dismissPairingDialog()
    }

    fun submitPairingPin(pin: String) {
        sessionController.submitPairingPin(pin) {
            _selectedTab.value = MainTab.DOWNLOAD
        }
    }

    fun refreshPairedPeerFiles() {
        sessionController.refreshPairedPeerFiles()
    }

    fun disconnectPairedPeer() {
        sessionController.disconnectPairedPeer()
    }

    fun downloadFromPairedPeer(remoteFile: RemoteSharedFile) {
        sessionController.downloadFromPairedPeer(remoteFile)
    }

    fun removeSharedItem(itemId: String) {
        sessionController.removeSharedItem(itemId)
    }

    fun cancelTransfer(transferId: String) {
        sessionController.cancelTransfer(transferId)
    }

    fun refreshReceivedFiles() {
        sessionController.refreshReceivedFiles()
    }

    fun clearReceivedHistoryListOnly() {
        sessionController.clearReceivedHistoryListOnly()
    }

    fun deleteReceivedFile(file: ReceivedFile) {
        sessionController.deleteReceivedFile(file)
    }

    fun deleteAllReceivedFiles() {
        sessionController.deleteAllReceivedFiles()
    }

    fun consumeUiMessage() {
        _uiMessage.value = null
    }

    fun addDocumentUris(uris: List<Uri>, hintMimeType: String? = null) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val accepted = uris.mapNotNull { uri ->
                persistReadPermissionIfSupported(uri)
                FileAllowList.inspectDocumentUri(context, uri, hintMimeType)
            }
            val skippedCount = uris.size - accepted.size
            if (accepted.isNotEmpty()) {
                sessionController.addSharedItems(accepted)
                _selectedTab.value = MainTab.UPLOAD
            }
            _uiMessage.value = when {
                accepted.isNotEmpty() && skippedCount > 0 ->
                    "Added ${accepted.size} item(s). Skipped $skippedCount unsupported file(s)."
                accepted.isNotEmpty() ->
                    "Added ${accepted.size} item(s) to Upload queue."
                else ->
                    "Only Photos, Videos, PDF, APK, ZIP, Folders, and .txt files are allowed."
            }
        }
    }

    fun addFolderUri(treeUri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            persistReadPermissionIfSupported(treeUri)
            val folderItem = FileAllowList.inspectTreeUri(context, treeUri)
            if (folderItem != null) {
                sessionController.addSharedItems(listOf(folderItem))
                _selectedTab.value = MainTab.UPLOAD
                _uiMessage.value = "Added folder \"${folderItem.displayName}\"."
            } else {
                _uiMessage.value = "Unable to read selected folder."
            }
        }
    }

    /**
     * Handles ACTION_SEND and ACTION_SEND_MULTIPLE share-sheet launches:
     * queues supported URIs straight into the Upload tab and switches to it automatically.
     */
    fun handleIncomingShareIntent(intent: Intent?) {
        val payload = ShareIntentParser.parse(intent) ?: return
        _selectedTab.value = MainTab.UPLOAD
        addDocumentUris(uris = payload.uris, hintMimeType = payload.mimeType)
    }

    private fun persistReadPermissionIfSupported(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }
}
