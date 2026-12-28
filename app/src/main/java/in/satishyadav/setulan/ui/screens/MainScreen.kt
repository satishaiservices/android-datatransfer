package `in`.satishyadav.setulan.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import `in`.satishyadav.setulan.data.model.DayNightMode
import `in`.satishyadav.setulan.data.model.MainTab
import `in`.satishyadav.setulan.data.model.NearbyDevice
import `in`.satishyadav.setulan.data.model.ReceivedFile
import `in`.satishyadav.setulan.data.model.RemoteSharedFile
import `in`.satishyadav.setulan.data.model.SessionUiState
import `in`.satishyadav.setulan.data.model.ThemePalette
import `in`.satishyadav.setulan.data.model.ThemePreferences
import `in`.satishyadav.setulan.ui.components.AboutBottomSheet
import `in`.satishyadav.setulan.ui.components.PeerPairingDialog
import `in`.satishyadav.setulan.ui.components.SessionControlCard
import `in`.satishyadav.setulan.ui.components.SetuLanTopBar
import `in`.satishyadav.setulan.ui.components.ThemeSettingsSheet
import `in`.satishyadav.setulan.ui.theme.SetuLanThemeExtras
import `in`.satishyadav.setulan.util.FileAllowList
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    sessionState: SessionUiState,
    selectedTab: MainTab,
    themePreferences: ThemePreferences,
    isDark: Boolean,
    pendingMessage: String?,
    onSelectTab: (MainTab) -> Unit,
    onToggleDayNight: () -> Unit,
    onSelectPalette: (ThemePalette) -> Unit,
    onSelectDayNightMode: (DayNightMode) -> Unit,
    onToggleSharing: () -> Unit,
    onStopSession: () -> Unit,
    onRefreshPin: () -> Unit,
    onNearbyDeviceClick: (NearbyDevice) -> Unit,
    onDismissPairingDialog: () -> Unit,
    onSubmitPairingPin: (String) -> Unit,
    onRefreshPeerFiles: () -> Unit,
    onDisconnectPeer: () -> Unit,
    onDownloadFromPeer: (RemoteSharedFile) -> Unit,
    onAddDocumentUris: (List<android.net.Uri>) -> Unit,
    onAddFolderUri: (android.net.Uri) -> Unit,
    onRemoveSharedItem: (String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onRefreshReceived: () -> Unit,
    onClearHistoryListOnly: () -> Unit,
    onDeleteReceivedFile: (ReceivedFile) -> Unit,
    onDeleteAllReceivedFiles: () -> Unit,
    onConsumeMessage: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val extras = SetuLanThemeExtras.colors

    var showAboutSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }

    // Android 13+ notification permission for the Foreground Service status & Stop action
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onToggleSharing()
    }

    val handleStartStopSharing = {
        if (!sessionState.isSharing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onToggleSharing()
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            onToggleSharing()
        }
    }

    // File Picker: OpenMultipleDocuments (strictly filtered to allow-listed MIME types)
    val multipleDocsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddDocumentUris(uris)
        }
    }

    // Folder Picker: OpenDocumentTree
    val folderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onAddFolderUri(treeUri)
        }
    }

    LaunchedEffect(pendingMessage) {
        if (!pendingMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(pendingMessage)
            onConsumeMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            SetuLanTopBar(
                isDark = isDark,
                isSharing = sessionState.isSharing,
                onToggleDayNight = onToggleDayNight,
                onOpenThemeSettings = { showThemeSheet = true },
                onOpenAbout = { showAboutSheet = true },
                onStopSession = onStopSession
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Wi-Fi disconnected state banner (zero internet needed, LAN only)
            if (!sessionState.isWifiConnected) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = extras.dangerContainer,
                    border = BorderStroke(1.dp, extras.danger.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = extras.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Wi-Fi disconnected. Connect to a local Wi-Fi router (no internet required).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Compact Session Control Card ABOVE the two tabs
            SessionControlCard(
                state = sessionState,
                onToggleSharing = handleStartStopSharing,
                onCopyUrl = { url ->
                    copyToClipboard(context, "SetuLAN URL", url)
                    coroutineScope.launch { snackbarHostState.showSnackbar("Copied URL: $url") }
                },
                onCopyPin = { pin ->
                    copyToClipboard(context, "SetuLAN PIN", pin)
                    coroutineScope.launch { snackbarHostState.showSnackbar("Copied PIN: $pin") }
                },
                onRefreshPin = onRefreshPin,
                onNearbyDeviceClick = onNearbyDeviceClick,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            // Strict Two-Tab Bar: Tab 1 = Download, Tab 2 = Upload
            PrimaryTabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                MainTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    Tab(
                        selected = isSelected,
                        onClick = { onSelectTab(tab) },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when (tab) {
                                        MainTab.DOWNLOAD -> Icons.Rounded.Download
                                        MainTab.UPLOAD -> Icons.Rounded.Upload
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    )
                }
            }

            // Never show Download and Upload together in one tab
            Crossfade(
                targetState = selectedTab,
                modifier = Modifier.weight(1f),
                label = "mainTabCrossfade"
            ) { tab ->
                when (tab) {
                    MainTab.DOWNLOAD -> DownloadTab(
                        activeTransfers = sessionState.activeIncomingTransfers,
                        pairedPeer = sessionState.pairedPeer,
                        receivedFiles = sessionState.receivedFiles,
                        onCancelTransfer = onCancelTransfer,
                        onRefreshPeerFiles = onRefreshPeerFiles,
                        onDisconnectPeer = onDisconnectPeer,
                        onDownloadFromPeer = onDownloadFromPeer,
                        onRefreshReceived = onRefreshReceived,
                        onClearHistoryListOnly = onClearHistoryListOnly,
                        onDeleteReceivedFile = onDeleteReceivedFile,
                        onDeleteAllReceivedFiles = onDeleteAllReceivedFiles,
                        onOpenReceivedFile = { file -> openReceivedFile(context, file) }
                    )

                    MainTab.UPLOAD -> UploadTab(
                        sharedItems = sessionState.sharedItems,
                        onAddFilesClick = { multipleDocsLauncher.launch(FileAllowList.pickerMimeTypes) },
                        onAddFolderClick = { folderTreeLauncher.launch(null) },
                        onRemoveItem = onRemoveSharedItem
                    )
                }
            }
        }
    }

    sessionState.pairingDialog?.let { dialogState ->
        PeerPairingDialog(
            state = dialogState,
            onDismiss = onDismissPairingDialog,
            onSubmitPin = onSubmitPairingPin
        )
    }

    if (showAboutSheet) {
        AboutBottomSheet(onDismiss = { showAboutSheet = false })
    }

    if (showThemeSheet) {
        ThemeSettingsSheet(
            preferences = themePreferences,
            onSelectPalette = onSelectPalette,
            onSelectDayNightMode = onSelectDayNightMode,
            onDismiss = { showThemeSheet = false }
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openReceivedFile(context: Context, file: ReceivedFile) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(file.uri, file.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, file.displayName)) }
}
