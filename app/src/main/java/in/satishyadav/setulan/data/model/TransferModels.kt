package `in`.satishyadav.setulan.data.model

import android.net.Uri
import java.util.UUID

enum class MainTab(val title: String) {
    DOWNLOAD("Download"),
    UPLOAD("Upload")
}

enum class AllowedFileCategory(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video"),
    PDF("PDF"),
    APK("APK"),
    ZIP("ZIP"),
    TEXT("TXT"),
    FOLDER("Folder")
}

data class SharedItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: AllowedFileCategory,
    val isDirectory: Boolean = false,
    val itemCount: Int? = null,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class ReceivedFile(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: AllowedFileCategory,
    val relativePath: String,
    val receivedAtMillis: Long
)

data class ActiveTransfer(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val speedMbPerSec: Double,
    val senderName: String = "LAN Peer",
    val isIncoming: Boolean = true
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class NearbyDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

data class RemoteSharedFile(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val category: String,
    val isDirectory: Boolean
)

data class PairedPeerSession(
    val device: NearbyDevice,
    val token: String,
    val remoteFiles: List<RemoteSharedFile> = emptyList(),
    val isLoadingFiles: Boolean = false,
    val errorMessage: String? = null
)

data class PairingDialogState(
    val targetDevice: NearbyDevice,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val lockoutRemainingSeconds: Int = 0
)

data class SessionUiState(
    val isSharing: Boolean = false,
    val isWifiConnected: Boolean = true,
    val serverPort: Int = DEFAULT_PORT,
    val localIp: String? = null,
    val sessionPin: String = "",
    val autoOffRemainingSeconds: Int = DEFAULT_AUTO_OFF_SECONDS,
    val nearbyDevices: List<NearbyDevice> = emptyList(),
    val activeIncomingTransfers: List<ActiveTransfer> = emptyList(),
    val activeOutgoingTransferCount: Int = 0,
    val receivedFiles: List<ReceivedFile> = emptyList(),
    val sharedItems: List<SharedItem> = emptyList(),
    val pairingDialog: PairingDialogState? = null,
    val pairedPeer: PairedPeerSession? = null,
    val statusMessage: String? = null
) {
    val serverUrl: String?
        get() = if (isSharing && !localIp.isNullOrBlank()) {
            "http://$localIp:$serverPort"
        } else {
            null
        }

    val totalActiveTransfers: Int
        get() = activeIncomingTransfers.size + activeOutgoingTransferCount

    val formattedAutoOff: String
        get() {
            val clamped = autoOffRemainingSeconds.coerceAtLeast(0)
            val minutes = clamped / 60
            val seconds = clamped % 60
            return "%02d:%02d".format(minutes, seconds)
        }

    companion object {
        const val DEFAULT_PORT = 8080
        const val DEFAULT_AUTO_OFF_SECONDS = 300 // 5 minutes inactivity auto-off
    }
}
