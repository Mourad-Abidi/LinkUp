package com.example.share.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.share.model.ConnectionMethod
import com.example.share.model.DiscoveredPeer
import com.example.share.model.HotspotCredentials
import com.example.share.model.TransferMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

/**
 * Real Android Wi-Fi, Mobile Hotspot (LocalOnlyHotspot), WifiNetworkSpecifier,
 * ConnectivityManager network observer, and Wi-Fi Direct (WifiP2pManager) controller.
 * Never simulates Wi-Fi/hotspot activation — reports real system states and errors honestly.
 */
class ShareNetworkController(private val context: Context) {

    private val appContext = context.applicationContext
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isWifiEnabled = MutableStateFlow(readWifiEnabled())
    val isWifiEnabled: StateFlow<Boolean> = _isWifiEnabled.asStateFlow()

    private val _wifiSsid = MutableStateFlow<String?>(null)
    val wifiSsid: StateFlow<String?> = _wifiSsid.asStateFlow()

    private val _activeHotspot = MutableStateFlow<HotspotCredentials?>(null)
    val activeHotspot: StateFlow<HotspotCredentials?> = _activeHotspot.asStateFlow()

    private val _hotspotError = MutableStateFlow<String?>(null)
    val hotspotError: StateFlow<String?> = _hotspotError.asStateFlow()

    private val _isStartingHotspot = MutableStateFlow(false)
    val isStartingHotspot: StateFlow<Boolean> = _isStartingHotspot.asStateFlow()

    private val _isJoiningHotspot = MutableStateFlow(false)
    val isJoiningHotspot: StateFlow<Boolean> = _isJoiningHotspot.asStateFlow()

    private val _hotspotJoinError = MutableStateFlow<String?>(null)
    val hotspotJoinError: StateFlow<String?> = _hotspotJoinError.asStateFlow()

    private val _wifiDirectPeers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val wifiDirectPeers: StateFlow<List<DiscoveredPeer>> = _wifiDirectPeers.asStateFlow()

    private val _wifiDirectStatus = MutableStateFlow<String?>(null)
    val wifiDirectStatus: StateFlow<String?> = _wifiDirectStatus.asStateFlow()

    private val _boundNetwork = MutableStateFlow<Network?>(null)
    val boundNetwork: StateFlow<Network?> = _boundNetwork.asStateFlow()

    private val _networkLostEvents = MutableStateFlow(0L)
    val networkLostEvents: StateFlow<Long> = _networkLostEvents.asStateFlow()

    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var specifierCallback: ConnectivityManager.NetworkCallback? = null
    private var p2pManager: WifiP2pManager? = null
    private var p2pChannel: WifiP2pManager.Channel? = null
    private var p2pReceiver: BroadcastReceiver? = null

    fun refreshWifiState(): Boolean {
        val enabled = readWifiEnabled()
        _isWifiEnabled.value = enabled
        _wifiSsid.value = readCurrentSsid()
        return enabled
    }

    private fun readWifiEnabled(): Boolean {
        return try {
            wifiManager?.isWifiEnabled ?: false
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun readCurrentSsid(): String? {
        return try {
            val info = wifiManager?.connectionInfo ?: return null
            val raw = info.ssid ?: return null
            val cleaned = raw.trim('"')
            if (cleaned.isBlank() || cleaned.equals("<unknown ssid>", ignoreCase = true)) null else cleaned
        } catch (_: Exception) {
            null
        }
    }

    fun hasNearbyWifiPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Opens the official Android Wi-Fi system panel (Android 10+) or Wi-Fi Settings fallback.
     */
    fun openWifiSystemControl() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    /**
     * Opens Android's Hotspot & Tethering Settings page as fallback when OEMs/OS block programmatic hotspot control.
     */
    fun openHotspotSystemSettings() {
        val candidates = listOf(
            Intent().apply {
                component = ComponentName("com.android.settings", "com.android.settings.TetherSettings")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            try {
                appContext.startActivity(intent)
                return
            } catch (_: Exception) {
                continue
            }
        }
    }

    /**
     * Monitors Wi-Fi network changes and fires [onLost] when connectivity drops mid-transfer.
     */
    fun startNetworkMonitoring(onAvailable: () -> Unit = {}, onLost: () -> Unit = {}) {
        stopNetworkMonitoring()
        refreshWifiState()
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshWifiState()
                onAvailable()
            }

            override fun onLost(network: Network) {
                refreshWifiState()
                _networkLostEvents.value = System.currentTimeMillis()
                onLost()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                refreshWifiState()
            }
        }
        networkCallback = callback
        try {
            cm.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            networkCallback = null
        }
    }

    fun stopNetworkMonitoring() {
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
    }

    /**
     * Starts a real Android LocalOnlyHotspot when supported and permitted.
     * Reports honest failure message if Android/OEM restricts direct activation.
     */
    @SuppressLint("MissingPermission")
    fun startLocalOnlyHotspot(
        onStarted: (HotspotCredentials) -> Unit = {},
        onFailed: (String) -> Unit = {}
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val msg = "Android 8.0+ is required for automatic local hotspot. Open Hotspot Settings to turn it on manually."
            _hotspotError.value = msg
            onFailed(msg)
            return
        }
        if (!hasNearbyWifiPermission()) {
            val permName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Nearby Wi-Fi Devices" else "Location"
            val msg = "$permName permission is required to start a local hotspot."
            _hotspotError.value = msg
            onFailed(msg)
            return
        }
        val wm = wifiManager
        if (wm == null) {
            val msg = "Wi-Fi hardware is unavailable on this device."
            _hotspotError.value = msg
            onFailed(msg)
            return
        }

        // Already active
        _activeHotspot.value?.let { existing ->
            onStarted(existing)
            return
        }

        _hotspotError.value = null
        _isStartingHotspot.value = true
        try {
            wm.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
                    _isStartingHotspot.value = false
                    if (reservation == null) {
                        val msg = "System did not return hotspot credentials. Please enable hotspot manually in Settings."
                        _hotspotError.value = msg
                        onFailed(msg)
                        return
                    }
                    hotspotReservation = reservation
                    val creds = extractHotspotCredentials(reservation)
                    if (creds == null) {
                        val msg = "Hotspot started, but SSID/password could not be read on this Android version."
                        _hotspotError.value = msg
                        onFailed(msg)
                        return
                    }
                    _activeHotspot.value = creds
                    onStarted(creds)
                }

                override fun onStopped() {
                    hotspotReservation = null
                    _activeHotspot.value = null
                    _isStartingHotspot.value = false
                }

                override fun onFailed(reason: Int) {
                    hotspotReservation = null
                    _activeHotspot.value = null
                    _isStartingHotspot.value = false
                    val msg = when (reason) {
                        WifiManager.LocalOnlyHotspotCallback.ERROR_NO_CHANNEL ->
                            "No Wi-Fi channel available for hotspot. Turn off existing hotspot or Wi-Fi and try again."
                        WifiManager.LocalOnlyHotspotCallback.ERROR_GENERIC ->
                            "Android could not start local hotspot automatically. Use Hotspot Settings instead."
                        WifiManager.LocalOnlyHotspotCallback.ERROR_INCOMPATIBLE_MODE ->
                            "Device is in an incompatible Wi-Fi mode. Turn off existing tethering and retry."
                        WifiManager.LocalOnlyHotspotCallback.ERROR_TETHERING_DISALLOWED ->
                            "Hotspot is restricted by system policy on this device."
                        else -> "Hotspot activation failed (code $reason)."
                    }
                    _hotspotError.value = msg
                    onFailed(msg)
                }
            }, mainHandler)
        } catch (se: SecurityException) {
            _isStartingHotspot.value = false
            val msg = "Permission denied while activating hotspot: ${se.message ?: "grant Nearby Wi-Fi Devices"}."
            _hotspotError.value = msg
            onFailed(msg)
        } catch (e: Exception) {
            _isStartingHotspot.value = false
            val msg = e.message ?: "Could not start local hotspot on this device."
            _hotspotError.value = msg
            onFailed(msg)
        }
    }

    private fun extractHotspotCredentials(reservation: WifiManager.LocalOnlyHotspotReservation): HotspotCredentials? {
        return try {
            val (ssid, psk) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cfg = reservation.softApConfiguration
                val rawSsid = cfg.ssid?.trim('"').orEmpty()
                val rawPsk = cfg.passphrase.orEmpty()
                rawSsid to rawPsk
            } else {
                @Suppress("DEPRECATION")
                val cfg = reservation.wifiConfiguration
                val rawSsid = cfg?.SSID?.trim('"').orEmpty()
                @Suppress("DEPRECATION")
                val rawPsk = cfg?.preSharedKey?.trim('"').orEmpty()
                rawSsid to rawPsk
            }
            if (ssid.isBlank()) return null
            HotspotCredentials(
                ssid = ssid,
                passphrase = psk,
                isSystemManaged = true,
                gatewayIp = getLocalIpv4Address(preferHotspot = true)
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Allows a user who manually enabled system hotspot to provide real credentials to encode in QR.
     */
    fun setManualHotspotCredentials(ssid: String, passphrase: String) {
        if (ssid.isBlank()) {
            _activeHotspot.value = null
            return
        }
        _hotspotError.value = null
        _activeHotspot.value = HotspotCredentials(
            ssid = ssid.trim(),
            passphrase = passphrase,
            isSystemManaged = false,
            gatewayIp = getLocalIpv4Address(preferHotspot = true)
        )
    }

    fun stopLocalOnlyHotspot() {
        runCatching { hotspotReservation?.close() }
        hotspotReservation = null
        _activeHotspot.value = null
        _isStartingHotspot.value = false
    }

    /**
     * Connects to a peer's hotspot using Android 10+ WifiNetworkSpecifier without requiring internet.
     * Binds future transfer sockets to the returned [Network].
     */
    fun connectToHotspot(
        ssid: String,
        passphrase: String,
        onConnected: (Network) -> Unit,
        onFailed: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val msg = "Join Wi-Fi network \"$ssid\" in system Wi-Fi settings, then return to LinkUp."
            _hotspotJoinError.value = msg
            onFailed(msg)
            return
        }
        val cm = connectivityManager
        if (cm == null) {
            val msg = "Network service unavailable on this device."
            _hotspotJoinError.value = msg
            onFailed(msg)
            return
        }
        releaseBoundHotspotNetwork()
        _isJoiningHotspot.value = true
        _hotspotJoinError.value = null

        val builder = WifiNetworkSpecifier.Builder().setSsid(ssid)
        if (passphrase.isNotBlank()) {
            builder.setWpa2Passphrase(passphrase)
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(builder.build())
            .build()

        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _boundNetwork.value = network
                _isJoiningHotspot.value = false
                _hotspotJoinError.value = null
                onConnected(network)
            }

            override fun onUnavailable() {
                _boundNetwork.value = null
                _isJoiningHotspot.value = false
                val msg = "Could not connect to hotspot \"$ssid\". Confirm it is active and credentials match."
                _hotspotJoinError.value = msg
                onFailed(msg)
            }

            override fun onLost(network: Network) {
                if (_boundNetwork.value == network) {
                    _boundNetwork.value = null
                    _networkLostEvents.value = System.currentTimeMillis()
                }
            }
        }
        specifierCallback = cb
        try {
            cm.requestNetwork(request, cb, 25_000)
        } catch (e: Exception) {
            specifierCallback = null
            _isJoiningHotspot.value = false
            val msg = e.message ?: "Failed requesting hotspot connection."
            _hotspotJoinError.value = msg
            onFailed(msg)
        }
    }

    fun releaseBoundHotspotNetwork() {
        val cb = specifierCallback
        specifierCallback = null
        _boundNetwork.value = null
        _isJoiningHotspot.value = false
        if (cb != null) {
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
    }

    /**
     * Starts real Wi-Fi Direct peer discovery via WifiP2pManager.
     */
    @SuppressLint("MissingPermission")
    fun startWifiDirectDiscovery() {
        if (!hasNearbyWifiPermission()) {
            _wifiDirectStatus.value = "Grant Nearby Wi-Fi Devices permission to scan Wi-Fi Direct peers."
            return
        }
        try {
            val manager = p2pManager ?: (appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager)?.also {
                p2pManager = it
            } ?: return
            val channel = p2pChannel ?: manager.initialize(appContext, Looper.getMainLooper(), null)?.also {
                p2pChannel = it
            } ?: return

            registerP2pReceiver(manager, channel)
            manager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _wifiDirectStatus.value = "Scanning Wi-Fi Direct nearby devices…"
                }

                override fun onFailure(reason: Int) {
                    _wifiDirectStatus.value = when (reason) {
                        WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct is not supported on this device."
                        WifiP2pManager.BUSY -> "Wi-Fi Direct is busy; retrying shortly."
                        else -> "Wi-Fi Direct discovery unavailable (code $reason)."
                    }
                }
            })
        } catch (_: Exception) {
            _wifiDirectStatus.value = "Wi-Fi Direct unavailable on this device."
        }
    }

    @SuppressLint("MissingPermission")
    fun connectWifiDirectPeer(
        deviceAddress: String,
        onConnectedIp: (String) -> Unit,
        onFailed: (String) -> Unit
    ) {
        val manager = p2pManager ?: return onFailed("Wi-Fi Direct not initialized.")
        val channel = p2pChannel ?: return onFailed("Wi-Fi Direct channel unavailable.")
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
        }
        try {
            manager.connect(channel, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _wifiDirectStatus.value = "Wi-Fi Direct pairing requested…"
                    mainHandler.postDelayed({
                        runCatching {
                            manager.requestConnectionInfo(channel) { info ->
                                val ownerIp = info?.groupOwnerAddress?.hostAddress
                                if (!ownerIp.isNullOrBlank()) {
                                    onConnectedIp(ownerIp)
                                }
                            }
                        }
                    }, 1500L)
                }

                override fun onFailure(reason: Int) {
                    val msg = "Wi-Fi Direct connection failed (code $reason)."
                    _wifiDirectStatus.value = msg
                    onFailed(msg)
                }
            })
        } catch (se: SecurityException) {
            onFailed("Permission denied for Wi-Fi Direct: ${se.message.orEmpty()}")
        }
    }

    fun stopWifiDirectDiscovery() {
        p2pReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
            p2pReceiver = null
        }
        val manager = p2pManager
        val channel = p2pChannel
        if (manager != null && channel != null) {
            runCatching { manager.stopPeerDiscovery(channel, null) }
        }
        _wifiDirectPeers.value = emptyList()
    }

    @SuppressLint("MissingPermission")
    private fun registerP2pReceiver(manager: WifiP2pManager, channel: WifiP2pManager.Channel) {
        if (p2pReceiver != null) return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        runCatching {
                            manager.requestPeers(channel) { peerList ->
                                val mapped = peerList.deviceList.mapNotNull { dev -> mapP2pDevice(dev) }
                                _wifiDirectPeers.value = mapped
                            }
                        }
                    }
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                        if (state == WifiP2pManager.WIFI_P2P_STATE_DISABLED) {
                            _wifiDirectStatus.value = "Wi-Fi Direct is disabled. Turn on Wi-Fi to scan."
                        }
                    }
                }
            }
        }
        p2pReceiver = receiver
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun mapP2pDevice(device: WifiP2pDevice): DiscoveredPeer? {
        val addr = device.deviceAddress ?: return null
        val name = device.deviceName?.ifBlank { "Nearby Android Device" } ?: "Nearby Android Device"
        return DiscoveredPeer(
            deviceId = "p2p_$addr",
            deviceName = name,
            ipAddress = "",
            port = 8989,
            transportType = TransferMode.NEARBY_P2P,
            connectionMethod = ConnectionMethod.NEARBY_DEVICES,
            isWifiDirect = true,
            wifiDirectDeviceAddress = addr,
            pinRequired = true
        )
    }

    /**
     * Resolves the best local IPv4 address for device-to-device sharing (prioritizing
     * hotspot/softap/p2p interfaces when hosting a hotspot, then wlan0).
     */
    fun getLocalIpv4Address(preferHotspot: Boolean = false): String {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val candidates = mutableListOf<Pair<Int, String>>()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val n = intf.name.lowercase()
                val addrs = Collections.list(intf.inetAddresses)
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val priority = when {
                            preferHotspot && (n.contains("ap") || n.contains("swlan") || n.contains("softap") || n.contains("tether")) -> 1
                            n.contains("p2p") -> 2
                            n.startsWith("wlan") -> 3
                            n.contains("ap") || n.contains("swlan") || n.contains("softap") -> 4
                            ip.startsWith("192.168.") || ip.startsWith("10.") -> 5
                            else -> 6
                        }
                        candidates.add(priority to ip)
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    fun cleanup() {
        stopNetworkMonitoring()
        stopWifiDirectDiscovery()
        releaseBoundHotspotNetwork()
        stopLocalOnlyHotspot()
    }
}
