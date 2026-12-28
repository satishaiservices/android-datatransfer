package `in`.satishyadav.setulan.data.session

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import `in`.satishyadav.setulan.data.model.NearbyDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages mDNS advertisement and peer discovery for nearby SetuLAN Android devices via NsdManager.
 * Acquires a WifiManager.MulticastLock (CHANGE_WIFI_MULTICAST_STATE) while discovering so
 * DNS-SD packets (_setulan._tcp.) are delivered reliably even on offline routers.
 */
class MdnsDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null

    private val _nearbyDevices = MutableStateFlow<List<NearbyDevice>>(emptyList())
    val nearbyDevices: StateFlow<List<NearbyDevice>> = _nearbyDevices.asStateFlow()

    private var registeredServiceName: String? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun startAdvertisingAndDiscovery(port: Int, deviceLabel: String = Build.MODEL.ifBlank { "Android" }) {
        stopAll()
        val manager = nsdManager ?: return

        acquireMulticastLock()

        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "SetuLAN-$deviceLabel"
            serviceType = SERVICE_TYPE
            setPort(port)
        }

        val regListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                registeredServiceName = info.serviceName
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                registeredServiceName = null
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = null
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = regListener
        runCatching {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, regListener)
        }

        val discListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != SERVICE_TYPE && !service.serviceType.startsWith("_setulan._tcp")) {
                    return
                }
                if (registeredServiceName != null && service.serviceName == registeredServiceName) {
                    return
                }
                resolveService(manager, service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _nearbyDevices.update { current ->
                    current.filterNot { it.id == service.serviceName }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { manager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { manager.stopServiceDiscovery(this) }
            }
        }
        discoveryListener = discListener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discListener)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(manager: NsdManager, service: NsdServiceInfo) {
        runCatching {
            manager.resolveService(
                service,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val host = serviceInfo.host?.hostAddress ?: return
                        val device = NearbyDevice(
                            id = serviceInfo.serviceName,
                            name = serviceInfo.serviceName.removePrefix("SetuLAN-").ifBlank { "LAN Device" },
                            host = host,
                            port = serviceInfo.port
                        )
                        _nearbyDevices.update { current ->
                            (current.filterNot { it.id == device.id } + device)
                                .sortedBy { it.name.lowercase() }
                        }
                    }
                }
            )
        }
    }

    fun stopAll() {
        val manager = nsdManager
        if (manager != null) {
            registrationListener?.let { listener ->
                runCatching { manager.unregisterService(listener) }
            }
            discoveryListener?.let { listener ->
                runCatching { manager.stopServiceDiscovery(listener) }
            }
        }
        registrationListener = null
        discoveryListener = null
        registeredServiceName = null
        releaseMulticastLock()
        _nearbyDevices.value = emptyList()
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("SetuLAN:MdnsLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    companion object {
        const val SERVICE_TYPE = "_setulan._tcp."
    }
}
