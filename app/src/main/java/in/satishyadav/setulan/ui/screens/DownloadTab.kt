package `in`.satishyadav.setulan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.satishyadav.setulan.data.model.ActiveTransfer
import `in`.satishyadav.setulan.data.model.AllowedFileCategory
import `in`.satishyadav.setulan.data.model.PairedPeerSession
import `in`.satishyadav.setulan.data.model.ReceivedFile
import `in`.satishyadav.setulan.data.model.RemoteSharedFile
import `in`.satishyadav.setulan.ui.theme.SetuLanThemeExtras
import `in`.satishyadav.setulan.util.formatFileSize
import java.util.Locale

@Composable
fun DownloadTab(
    activeTransfers: List<ActiveTransfer>,
    pairedPeer: PairedPeerSession?,
    receivedFiles: List<ReceivedFile>,
    onCancelTransfer: (String) -> Unit,
    onRefreshPeerFiles: () -> Unit,
    onDisconnectPeer: () -> Unit,
    onDownloadFromPeer: (RemoteSharedFile) -> Unit,
    onRefreshReceived: () -> Unit,
    onClearHistoryListOnly: () -> Unit,
    onDeleteReceivedFile: (ReceivedFile) -> Unit,
    onDeleteAllReceivedFiles: () -> Unit,
    onOpenReceivedFile: (ReceivedFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = SetuLanThemeExtras.colors
    var showClearDialog by remember { mutableStateOf(false) }
    var filePendingDelete by remember { mutableStateOf<ReceivedFile?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Active Incoming Transfers Section
        item(key = "header_active") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Active Incoming",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${activeTransfers.size} active",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.mutedText
                )
            }
        }

        if (activeTransfers.isEmpty()) {
            item(key = "empty_active") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = extras.cardContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ready to receive files",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Incoming transfers from LAN peers appear here with live speed & cancel controls.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                }
            }
        } else {
            items(activeTransfers, key = { it.id }) { transfer ->
                ActiveIncomingTransferCard(
                    transfer = transfer,
                    onCancel = { onCancelTransfer(transfer.id) }
                )
            }
        }

        // Paired Android Peer Browser (when paired via mDNS + POST /api/pair)
        if (pairedPeer != null) {
            item(key = "paired_peer_header") {
                PairedPeerSectionHeader(
                    peer = pairedPeer,
                    onRefresh = onRefreshPeerFiles,
                    onDisconnect = onDisconnectPeer
                )
            }

            when {
                pairedPeer.isLoadingFiles -> {
                    item(key = "peer_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Loading shared files from ${pairedPeer.device.name}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                }

                !pairedPeer.errorMessage.isNullOrBlank() -> {
                    item(key = "peer_error") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = extras.dangerContainer,
                            border = BorderStroke(1.dp, extras.danger.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = pairedPeer.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                pairedPeer.remoteFiles.isEmpty() -> {
                    item(key = "peer_empty") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = extras.cardContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "${pairedPeer.device.name} hasn't shared any files yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                else -> {
                    items(pairedPeer.remoteFiles, key = { "remote-${it.id}" }) { remote ->
                        RemoteFileRow(
                            file = remote,
                            onDownload = { onDownloadFromPeer(remote) }
                        )
                    }
                }
            }
        }

        // Received Files Saved in Downloads/SetuLAN/
        item(key = "header_received") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Received Files",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Saved in Downloads/SetuLAN/",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (receivedFiles.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = extras.danger)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    TextButton(
                        onClick = onRefreshReceived,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (receivedFiles.isEmpty()) {
            item(key = "empty_received") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inbox,
                            contentDescription = null,
                            tint = extras.mutedText.copy(alpha = 0.7f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No received files yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Files sent from another device on your LAN will be saved automatically in Downloads/SetuLAN/.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
            }
        } else {
            items(receivedFiles, key = { it.id }) { file ->
                ReceivedFileRow(
                    file = file,
                    onClick = { onOpenReceivedFile(file) },
                    onDeleteClick = { filePendingDelete = file }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showClearDialog) {
        ClearHistoryDialog(
            fileCount = receivedFiles.size,
            onDismiss = { showClearDialog = false },
            onHideListOnly = {
                showClearDialog = false
                onClearHistoryListOnly()
            },
            onDeleteAllFiles = {
                showClearDialog = false
                onDeleteAllReceivedFiles()
            }
        )
    }

    filePendingDelete?.let { target ->
        DeleteSingleFileDialog(
            file = target,
            onDismiss = { filePendingDelete = null },
            onConfirmDelete = {
                filePendingDelete = null
                onDeleteReceivedFile(target)
            }
        )
    }
}

@Composable
private fun PairedPeerSectionHeader(
    peer: PairedPeerSession,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = extras.successContainer,
        border = BorderStroke(1.dp, extras.success.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Devices,
                contentDescription = null,
                tint = extras.success,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Paired: ${peer.device.name}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${peer.device.host}:${peer.device.port}",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh peer files", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDisconnect, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.LinkOff,
                    contentDescription = "Disconnect peer",
                    tint = extras.danger,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun RemoteFileRow(
    file: RemoteSharedFile,
    onDownload: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = extras.cardContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (file.isDirectory) Icons.Rounded.FolderZip else Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.category} • ${formatFileSize(file.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }
            FilledTonalButton(
                onClick = onDownload,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(
                    text = if (file.isDirectory) "ZIP" else "Get",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ActiveIncomingTransferCard(
    transfer: ActiveTransfer,
    onCancel: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    val speedLabel = String.format(Locale.US, "%.1f MB/s", transfer.speedMbPerSec)
    val sizeLabel = "${formatFileSize(transfer.bytesTransferred)} / ${formatFileSize(transfer.totalBytes)}"

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transfer.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$speedLabel • $sizeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel transfer",
                        tint = extras.danger,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { transfer.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun ReceivedFileRow(
    file: ReceivedFile,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = extras.cardContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(file.category),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = file.relativePath.ifBlank { "Downloads/SetuLAN/" },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = formatFileSize(file.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${file.displayName}",
                    tint = extras.mutedText,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ClearHistoryDialog(
    fileCount: Int,
    onDismiss: () -> Unit,
    onHideListOnly: () -> Unit,
    onDeleteAllFiles: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = extras.danger
            )
        },
        title = { Text("Clear Received History", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose how to clear the $fileCount file(s) currently shown from Downloads/SetuLAN/:",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
                FilledTonalButton(
                    onClick = onHideListOnly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Hide List Only (Keep Files Safe)")
                }
                FilledTonalButton(
                    onClick = onDeleteAllFiles,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = extras.dangerContainer,
                        contentColor = extras.danger
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete All $fileCount File(s) from Phone")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun DeleteSingleFileDialog(
    file: ReceivedFile,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = extras.danger
            )
        },
        title = { Text("Delete File?", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "Permanently delete \"${file.displayName}\" (${formatFileSize(file.sizeBytes)}) " +
                    "from Downloads/SetuLAN/?",
                style = MaterialTheme.typography.bodySmall,
                color = extras.mutedText
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = extras.danger)
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

internal fun categoryIcon(category: AllowedFileCategory): ImageVector = when (category) {
    AllowedFileCategory.PHOTO -> Icons.Rounded.Image
    AllowedFileCategory.VIDEO -> Icons.Rounded.VideoFile
    AllowedFileCategory.PDF -> Icons.Rounded.PictureAsPdf
    AllowedFileCategory.APK -> Icons.Rounded.Android
    AllowedFileCategory.ZIP -> Icons.Rounded.FolderZip
    AllowedFileCategory.TEXT -> Icons.Rounded.Description
    AllowedFileCategory.FOLDER -> Icons.Rounded.Folder
}
