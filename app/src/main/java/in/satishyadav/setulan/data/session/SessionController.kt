package `in`.satishyadav.setulan.data.session

import android.content.Context
import `in`.satishyadav.setulan.data.model.ActiveTransfer
import `in`.satishyadav.setulan.data.model.NearbyDevice
import `in`.satishyadav.setulan.data.model.PairedPeerSession
import `in`.satishyadav.setulan.data.model.PairingDialogState
import `in`.satishyadav.setulan.data.model.ReceivedFile
import `in`.satishyadav.setulan.data.model.RemoteSharedFile
import `in`.satishyadav.setulan.data.model.SessionUiState
import `in`.satishyadav.setulan.data.model.SharedItem
import `in`.satishyadav.setulan.data.model.ThemePalette
import `in`.satishyadav.setulan.data.repository.ReceivedFilesRepository
import `in`.satishyadav.setulan.data.repository.ThemePreferencesRepository
import `in`.satishyadav.setulan.service.LanTransferService
import `in`.satishyadav.setulan.ui.theme.resolveIsDark
import `in`.satishyadav.setulan.util.InactivityTracker
import `in`.satishyadav.setulan.util.PinSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * App-scoped LAN session engine shared by [LanTransferService] and [in.satishyadav.setulan.ui.SetuLanViewModel].
 *
 * Guarantees:
 * - In-memory UUID allow-list (`Map<String, SharedItem>`) with zero raw path exposure
 * - In-memory SecureRandom session tokens invalidated on stop/timeout
 * - 5-minute inactivity auto-off driven by `lastActivityTimestamp` (never shuts down mid-transfer)
 * - Immediate stop/cancel across Ktor CIO server, mDNS, Foreground Service, locks, allow-list & PIN
 */
class SessionController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val mdnsManager = MdnsDiscoveryManager(appContext)
    private val receivedFilesRepository = ReceivedFilesRepository(appContext)
    private val themePreferencesRepository = ThemePreferencesRepository(appContext)
    private val pairingClient = PeerPairingClient(appContext)

    // Strictly in-memory security state
    private val sharedAllowList = ConcurrentHashMap<String, SharedItem>()
    private val pinSessionManager = PinSessionManager(maxFailures = 5, lockoutDurationMs = 30_000L)
    private val inactivityTracker = InactivityTracker(timeoutMillis = InactivityTracker.DEFAULT_TIMEOUT_MILLIS)
    private val cancelledTransferIds = ConcurrentHashMap.newKeySet<String>()
    private val outgoingTransferCounter = AtomicInteger(0)
    private val activeDownloadJobs = ConcurrentHashMap<String, Job>()

    private var inactivityWatchdogJob: Job? = null
    private var lockoutCountdownJob: Job? = null

    private val _state = MutableStateFlow(
        SessionUiState(isWifiConnected = NetworkUtils.isLanConnected(appContext))
    )
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    private val serverManager = LocalServerManager(
        context = appContext,
        callbacks = object : ServerCallbacks {
            override fun getPin(): String = _state.value.sessionPin
            override fun getSharedItemsMap(): Map<String, SharedItem> = sharedAllowList.toMap()
            override fun getThemePalette(): ThemePalette = themePreferencesRepository.load().palette
            override fun isDarkTheme(): Boolean = resolveIsDark(themePreferencesRepository.load().dayNightMode)
            override fun getRemainingAutoOffSeconds(): Int = computeRemainingSeconds()

            override fun validateToken(token: String?): Boolean = pinSessionManager.validateToken(token)

            override fun registerToken(token: String) {
                pinSessionManager.registerExternalToken(token)
            }

            override fun revokeToken(token: String?) {
                pinSessionManager.revokeToken(token)
            }

            override fun touchActivity() {
                inactivityTracker.markActivity()
            }

            override fun onOutgoingTransferDelta(delta: Int) {
                val count = outgoingTransferCounter.addAndGet(delta).coerceAtLeast(0)
                if (delta < 0 && count == 0) outgoingTransferCounter.set(0)
                inactivityTracker.markActivity()
                _state.update { it.copy(activeOutgoingTransferCount = count) }
            }

            override fun onIncomingTransferStarted(transfer: ActiveTransfer) {
                inactivityTracker.markActivity()
                _state.update { current ->
                    current.copy(activeIncomingTransfers = current.activeIncomingTransfers + transfer)
                }
            }

            override fun onIncomingTransferUpdated(transfer: ActiveTransfer) {
                inactivityTracker.markActivity()
                _state.update { current ->
                    val updated = current.activeIncomingTransfers.map { existing ->
                        if (existing.id == transfer.id) transfer else existing
                    }
                    current.copy(activeIncomingTransfers = updated)
                }
            }

            override fun onIncomingTransferFinished(transferId: String) {
                cancelledTransferIds.remove(transferId)
                inactivityTracker.markActivity()
                _state.update { current ->
                    current.copy(
                        activeIncomingTransfers = current.activeIncomingTransfers.filterNot { it.id == transferId }
                    )
                }
            }

            override fun isTransferCancelled(transferId: String): Boolean =
                transferId in cancelledTransferIds

            override fun onReceivedFilesChanged() {
                refreshReceivedFiles()
            }
        }
    )

    init {
        scope.launch {
            mdnsManager.nearbyDevices.collect { devices ->
                _state.update { it.copy(nearbyDevices = devices) }
            }
        }
        scope.launch {
            NetworkUtils.observeLanConnectivity(appContext).collect { connected ->
                val ip = if (connected) NetworkUtils.getLocalIpv4Address() else null
                _state.update { current ->
                    current.copy(
                        isWifiConnected = connected,
                        localIp = if (current.isSharing) ip else current.localIp,
                        statusMessage = if (!connected && current.isSharing) {
                            "Wi-Fi disconnected. Reconnect to the router to resume transfers."
                        } else {
                            current.statusMessage
                        }
                    )
                }
            }
        }
        refreshReceivedFiles()
    }

    fun toggleSharing() {
        if (_state.value.isSharing) {
            pauseSharing()
        } else {
            startSharing()
        }
    }

    fun startSharing() {
        val connected = NetworkUtils.isLanConnected(appContext)
        val localIp = NetworkUtils.getLocalIpv4Address()
        if (!connected || localIp.isNullOrBlank()) {
            _state.update {
                it.copy(
                    isWifiConnected = false,
                    statusMessage = "Wi-Fi not connected. Connect to a local Wi-Fi network (no internet needed) and try again."
                )
            }
            return
        }

        val pin = pinSessionManager.startOrEnsurePin()
        val port = _state.value.serverPort
        inactivityTracker.markActivity()
        cancelledTransferIds.clear()

        _state.update {
            it.copy(
                isSharing = true,
                isWifiConnected = true,
                localIp = localIp,
                sessionPin = pin,
                autoOffRemainingSeconds = SessionUiState.DEFAULT_AUTO_OFF_SECONDS,
                statusMessage = null
            )
        }

        scope.launch {
            val result = serverManager.start(port = port)
            if (result.isFailure) {
                _state.update {
                    it.copy(
                        isSharing = false,
                        statusMessage = "Unable to start local HTTP server on port $port."
                    )
                }
                return@launch
            }
            mdnsManager.startAdvertisingAndDiscovery(port = port)
            runCatching { LanTransferService.start(appContext) }
            startInactivityWatchdog()
        }
    }

    fun pauseSharing() {
        inactivityWatchdogJob?.cancel()
        inactivityWatchdogJob = null
        cancelAllActiveTransfers()
        pinSessionManager.clearSession()
        mdnsManager.stopAll()
        LanTransferService.stop(appContext)
        scope.launch { serverManager.stop() }
        _state.update {
            it.copy(
                isSharing = false,
                sessionPin = "",
                activeOutgoingTransferCount = 0,
                autoOffRemainingSeconds = SessionUiState.DEFAULT_AUTO_OFF_SECONDS,
                statusMessage = "Sharing paused"
            )
        }
    }

    /**
     * Triggered by Top-Bar Power button, Notification "Stop" action, or 5-min auto-off timeout.
     * Immediately cancels all active coroutine IO streams, stops Ktor server & Foreground Service,
     * unregisters mDNS, clears in-memory allow-list, clears session PIN, and revokes all tokens.
     */
    fun terminateSessionImmediately(
        stopServiceToo: Boolean = true,
        message: String = "Session stopped, allow-list & PIN cleared"
    ) {
        inactivityWatchdogJob?.cancel()
        inactivityWatchdogJob = null
        lockoutCountdownJob?.cancel()
        lockoutCountdownJob = null

        cancelAllActiveTransfers()
        mdnsManager.stopAll()
        if (stopServiceToo) {
            LanTransferService.stop(appContext)
        }
        scope.launch { serverManager.stop() }

        sharedAllowList.clear()
        pinSessionManager.clearSession()
        outgoingTransferCounter.set(0)

        _state.update {
            it.copy(
                isSharing = false,
                localIp = null,
                sessionPin = "",
                autoOffRemainingSeconds = SessionUiState.DEFAULT_AUTO_OFF_SECONDS,
                nearbyDevices = emptyList(),
                activeIncomingTransfers = emptyList(),
                activeOutgoingTransferCount = 0,
                sharedItems = emptyList(),
                pairingDialog = null,
                pairedPeer = null,
                statusMessage = message
            )
        }
    }

    fun refreshPin() {
        val nextPin = pinSessionManager.refreshPin()
        serverManager.resetRateLimiter()
        inactivityTracker.markActivity()
        _state.update {
            it.copy(
                sessionPin = nextPin,
                autoOffRemainingSeconds = if (it.isSharing) {
                    SessionUiState.DEFAULT_AUTO_OFF_SECONDS
                } else {
                    it.autoOffRemainingSeconds
                },
                statusMessage = "New PIN generated. Existing sessions locked."
            )
        }
    }

    fun addSharedItems(newItems: List<SharedItem>) {
        if (newItems.isEmpty()) return
        val existingUris = sharedAllowList.values.mapTo(mutableSetOf()) { it.uri }
        newItems.forEach { item ->
            if (item.uri !in existingUris) {
                sharedAllowList[item.id] = item
                existingUris.add(item.uri)
            }
        }
        inactivityTracker.markActivity()
        _state.update {
            it.copy(sharedItems = sharedAllowList.values.sortedBy { s -> s.addedAtMillis })
        }
    }

    fun removeSharedItem(itemId: String) {
        sharedAllowList.remove(itemId)
        _state.update {
            it.copy(sharedItems = sharedAllowList.values.sortedBy { s -> s.addedAtMillis })
        }
    }

    fun cancelTransfer(transferId: String) {
        cancelledTransferIds.add(transferId)
        activeDownloadJobs.remove(transferId)?.cancel()
        _state.update { current ->
            current.copy(
                activeIncomingTransfers = current.activeIncomingTransfers.filterNot { it.id == transferId }
            )
        }
    }

    fun refreshReceivedFiles() {
        scope.launch {
            val files = receivedFilesRepository.loadReceivedFiles()
            _state.update { it.copy(receivedFiles = files) }
        }
    }

    fun clearReceivedHistoryListOnly() {
        receivedFilesRepository.clearHistoryListOnly()
        _state.update {
            it.copy(
                receivedFiles = emptyList(),
                statusMessage = "History cleared (files kept safely in Downloads/SetuLAN/)"
            )
        }
    }

    fun deleteReceivedFile(file: ReceivedFile) {
        scope.launch {
            val deleted = receivedFilesRepository.deleteFile(file)
            val msg = if (deleted) {
                "Deleted \"${file.displayName}\" from Downloads/SetuLAN/"
            } else {
                "Could not delete \"${file.displayName}\". Delete it from the Files app."
            }
            _state.update { it.copy(statusMessage = msg) }
            refreshReceivedFiles()
        }
    }

    fun deleteAllReceivedFiles() {
        val snapshot = _state.value.receivedFiles
        if (snapshot.isEmpty()) return
        scope.launch {
            val deletedCount = receivedFilesRepository.deleteFiles(snapshot)
            receivedFilesRepository.clearHistoryListOnly()
            val msg = if (deletedCount == snapshot.size) {
                "Deleted $deletedCount file(s) from Downloads/SetuLAN/"
            } else {
                "Deleted $deletedCount of ${snapshot.size} file(s). Some files may require Files app."
            }
            _state.update { it.copy(statusMessage = msg) }
            refreshReceivedFiles()
        }
    }

    // --- Android ↔ Android mDNS Peer Pairing ---

    fun openPairingDialog(device: NearbyDevice) {
        lockoutCountdownJob?.cancel()
        _state.update {
            it.copy(pairingDialog = PairingDialogState(targetDevice = device))
        }
    }

    fun dismissPairingDialog() {
        lockoutCountdownJob?.cancel()
        _state.update { it.copy(pairingDialog = null) }
    }

    fun submitPairingPin(pin: String, onPaired: () -> Unit) {
        val dialog = _state.value.pairingDialog ?: return
        if (dialog.isSubmitting || dialog.lockoutRemainingSeconds > 0) return

        _state.update { it.copy(pairingDialog = dialog.copy(isSubmitting = true, errorMessage = null)) }
        scope.launch {
            when (val result = pairingClient.pairWithDevice(dialog.targetDevice, pin)) {
                is PairResult.Success -> {
                    val peerSession = PairedPeerSession(
                        device = dialog.targetDevice,
                        token = result.token,
                        isLoadingFiles = true
                    )
                    _state.update {
                        it.copy(
                            pairingDialog = null,
                            pairedPeer = peerSession,
                            statusMessage = "Paired with ${dialog.targetDevice.name}"
                        )
                    }
                    onPaired()
                    refreshPairedPeerFiles()
                }

                is PairResult.Locked -> {
                    startPairingLockoutCountdown(dialog.targetDevice, result.retryAfterSeconds, result.message)
                }

                is PairResult.Error -> {
                    _state.update {
                        it.copy(
                            pairingDialog = dialog.copy(
                                isSubmitting = false,
                                errorMessage = result.message
                            )
                        )
                    }
                }
            }
        }
    }

    private fun startPairingLockoutCountdown(device: NearbyDevice, seconds: Int, initialMsg: String) {
        lockoutCountdownJob?.cancel()
        lockoutCountdownJob = scope.launch {
            var remaining = seconds.coerceAtLeast(1)
            while (remaining > 0) {
                _state.update { current ->
                    if (current.pairingDialog?.targetDevice?.id == device.id) {
                        current.copy(
                            pairingDialog = PairingDialogState(
                                targetDevice = device,
                                isSubmitting = false,
                                errorMessage = "Too many failed attempts. Try again in ${remaining}s.",
                                lockoutRemainingSeconds = remaining
                            )
                        )
                    } else {
                        current
                    }
                }
                delay(1_000L)
                remaining--
            }
            _state.update { current ->
                if (current.pairingDialog?.targetDevice?.id == device.id) {
                    current.copy(
                        pairingDialog = PairingDialogState(
                            targetDevice = device,
                            isSubmitting = false,
                            errorMessage = null,
                            lockoutRemainingSeconds = 0
                        )
                    )
                } else {
                    current
                }
            }
        }
        if (initialMsg.isNotBlank()) {
            _state.update { it.copy(statusMessage = initialMsg) }
        }
    }

    fun refreshPairedPeerFiles() {
        val peer = _state.value.pairedPeer ?: return
        _state.update { it.copy(pairedPeer = peer.copy(isLoadingFiles = true, errorMessage = null)) }
        scope.launch {
            val result = pairingClient.fetchRemoteFiles(peer.device, peer.token)
            _state.update { current ->
                val activePeer = current.pairedPeer ?: return@update current
                if (result.isSuccess) {
                    current.copy(
                        pairedPeer = activePeer.copy(
                            remoteFiles = result.getOrDefault(emptyList()),
                            isLoadingFiles = false,
                            errorMessage = null
                        )
                    )
                } else {
                    current.copy(
                        pairedPeer = activePeer.copy(
                            isLoadingFiles = false,
                            errorMessage = result.exceptionOrNull()?.message ?: "Unable to load peer files."
                        )
                    )
                }
            }
        }
    }

    fun disconnectPairedPeer() {
        _state.update { it.copy(pairedPeer = null) }
    }

    fun downloadFromPairedPeer(remoteFile: RemoteSharedFile) {
        val peer = _state.value.pairedPeer ?: return
        val transferId = "peer-${remoteFile.id}-${System.currentTimeMillis()}"
        val displayFileName = if (remoteFile.isDirectory) "${remoteFile.name}.zip" else remoteFile.name

        val initialTransfer = ActiveTransfer(
            id = transferId,
            fileName = displayFileName,
            bytesTransferred = 0L,
            totalBytes = remoteFile.sizeBytes,
            speedMbPerSec = 0.0,
            senderName = peer.device.name,
            isIncoming = true
        )
        _state.update { it.copy(activeIncomingTransfers = it.activeIncomingTransfers + initialTransfer) }

        val job = scope.launch {
            inactivityTracker.markActivity()
            val result = pairingClient.downloadRemoteFileToDownloads(
                device = peer.device,
                token = peer.token,
                remoteFile = remoteFile,
                onProgress = { bytesRead, total, speed ->
                    inactivityTracker.markActivity()
                    _state.update { current ->
                        current.copy(
                            activeIncomingTransfers = current.activeIncomingTransfers.map { t ->
                                if (t.id == transferId) {
                                    t.copy(
                                        bytesTransferred = bytesRead,
                                        totalBytes = total,
                                        speedMbPerSec = speed
                                    )
                                } else {
                                    t
                                }
                            }
                        )
                    }
                }
            )
            activeDownloadJobs.remove(transferId)
            _state.update { current ->
                current.copy(
                    activeIncomingTransfers = current.activeIncomingTransfers.filterNot { it.id == transferId },
                    statusMessage = if (result.isSuccess) {
                        "Saved \"${result.getOrNull()}\" to Downloads/SetuLAN/"
                    } else {
                        result.exceptionOrNull()?.message ?: "Download cancelled or failed."
                    }
                )
            }
            if (result.isSuccess) refreshReceivedFiles()
        }
        activeDownloadJobs[transferId] = job
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    private fun startInactivityWatchdog() {
        inactivityWatchdogJob?.cancel()
        inactivityWatchdogJob = scope.launch {
            while (_state.value.isSharing) {
                delay(1_000L)
                val hasActiveTransfers = _state.value.totalActiveTransfers > 0
                val remaining = inactivityTracker.remainingSeconds(hasActiveTransfers)
                _state.update { it.copy(autoOffRemainingSeconds = remaining) }

                if (inactivityTracker.isExpired(hasActiveTransfers)) {
                    terminateSessionImmediately(
                        stopServiceToo = true,
                        message = "Session auto-stopped after 5 minutes of inactivity."
                    )
                    break
                }
            }
        }
    }

    private fun computeRemainingSeconds(): Int =
        inactivityTracker.remainingSeconds(hasActiveTransfers = _state.value.totalActiveTransfers > 0)

    private fun cancelAllActiveTransfers() {
        _state.value.activeIncomingTransfers.forEach { cancelledTransferIds.add(it.id) }
        activeDownloadJobs.values.forEach { it.cancel() }
        activeDownloadJobs.clear()
        outgoingTransferCounter.set(0)
        _state.update { it.copy(activeIncomingTransfers = emptyList(), activeOutgoingTransferCount = 0) }
    }
}
