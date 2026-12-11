package com.rollyboy.walkietalkie.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class P2pPeerUi(
    val deviceName: String,
    val deviceAddress: String,
    val walkieName: String = "",
    val walkieId: String = "",
    val isWalkieApp: Boolean = false,
    val status: Int = WifiP2pDevice.AVAILABLE
)

data class WifiDirectState(
    val isEnabled: Boolean = false,
    val isConnected: Boolean = false,
    val isGroupOwner: Boolean = false,
    val groupOwnerIp: String = "",
    val statusText: String = "Idle",
    val peers: List<P2pPeerUi> = emptyList(),
    val clientCount: Int = 0
)

class WifiDirectManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onGroupUpdated: (isConnected: Boolean, isGroupOwner: Boolean, groupOwnerIp: String) -> Unit
) {
    private val manager = context.applicationContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null

    private val _state = MutableStateFlow(WifiDirectState())
    val state: StateFlow<WifiDirectState> = _state.asStateFlow()

    private val walkieMetaByMac = mutableMapOf<String, Pair<String, String>>() // mac -> (name, id)
    private var myUserId: String = ""
    private var myDisplayName: String = ""
    private var currentCh: Int = 7
    private var receiverRegistered = false
    private var discoveryJob: Job? = null
    private var lastAutoConnectAttemptMs = 0L
    private var serviceInfo: WifiP2pDnsSdServiceInfo? = null
    private var serviceRequest: WifiP2pDnsSdServiceRequest? = null

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val stateInt = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    val enabled = stateInt == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _state.value = _state.value.copy(
                        isEnabled = enabled,
                        statusText = if (enabled) "Wi-Fi Direct Ready" else "Turn ON Wi-Fi"
                    )
                    if (enabled && hasP2pPermission()) {
                        registerDnsSdService()
                        startDiscoveryCycle()
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    if (hasP2pPermission()) {
                        channel?.let { ch ->
                            manager?.requestPeers(ch) { peerList ->
                                val mapped = peerList.deviceList.map { dev ->
                                    val meta = walkieMetaByMac[dev.deviceAddress]
                                    P2pPeerUi(
                                        deviceName = dev.deviceName.orEmpty().ifBlank { "Android Phone" },
                                        deviceAddress = dev.deviceAddress.orEmpty(),
                                        walkieName = meta?.first.orEmpty(),
                                        walkieId = meta?.second.orEmpty(),
                                        isWalkieApp = meta != null,
                                        status = dev.status
                                    )
                                }.sortedByDescending { it.isWalkieApp }

                                _state.value = _state.value.copy(peers = mapped)
                                maybeAutoConnect(mapped)
                            }
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val netInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    val ch = channel ?: return
                    if (netInfo?.isConnected == true) {
                        manager?.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
                            val ownerIp = info?.groupOwnerAddress?.hostAddress.orEmpty()
                            val isGo = info?.isGroupOwner == true
                            val formed = info?.groupFormed == true
                            _state.value = _state.value.copy(
                                isConnected = formed,
                                isGroupOwner = isGo,
                                groupOwnerIp = ownerIp,
                                statusText = if (formed) "Direct Connected" else "Wi-Fi Direct Ready"
                            )
                            onGroupUpdated(formed, isGo, ownerIp)
                        }
                        if (hasP2pPermission()) {
                            manager?.requestGroupInfo(ch) { group ->
                                val clients = group?.clientList?.size ?: 0
                                _state.value = _state.value.copy(clientCount = clients)
                            }
                        }
                    } else {
                        _state.value = _state.value.copy(
                            isConnected = false,
                            isGroupOwner = false,
                            groupOwnerIp = "",
                            clientCount = 0,
                            statusText = if (_state.value.isEnabled) "Scanning Direct..." else "Turn ON Wi-Fi"
                        )
                        onGroupUpdated(false, false, "")
                    }
                }
            }
        }
    }

    fun hasP2pPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun start(userId: String, displayName: String, channelNum: Int) {
        myUserId = userId
        myDisplayName = displayName
        currentCh = channelNum

        if (manager == null) {
            _state.value = _state.value.copy(statusText = "Wi-Fi Direct unsupported")
            return
        }
        if (channel == null) {
            channel = manager.initialize(context.applicationContext, Looper.getMainLooper(), null)
        }

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.applicationContext.registerReceiver(receiver, filter)
            }
            receiverRegistered = true
        }

        if (hasP2pPermission()) {
            registerDnsSdService()
            startDiscoveryLoop()
        }
    }

    fun updateIdentity(userId: String, displayName: String, channelNum: Int) {
        val changed = myUserId != userId || myDisplayName != displayName || currentCh != channelNum
        myUserId = userId
        myDisplayName = displayName
        currentCh = channelNum
        if (changed && hasP2pPermission()) {
            registerDnsSdService()
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerDnsSdService() {
        val ch = channel ?: return
        val mgr = manager ?: return
        if (!hasP2pPermission() || myDisplayName.isBlank()) return

        val txt = mapOf(
            "id" to myUserId,
            "name" to myDisplayName,
            "ch" to currentCh.toString()
        )

        val newInfo = WifiP2pDnsSdServiceInfo.newInstance("WalkieTalkie", SERVICE_TYPE, txt)
        mgr.clearLocalServices(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                serviceInfo = newInfo
                mgr.addLocalService(ch, newInfo, null)
            }

            override fun onFailure(reason: Int) {
                serviceInfo = newInfo
                mgr.addLocalService(ch, newInfo, null)
            }
        })

        mgr.setDnsSdResponseListeners(
            ch,
            { _, _, _ -> },
            { fullDomainName, record, srcDevice ->
                if (fullDomainName.contains("_walkietalkie", ignoreCase = true) && srcDevice != null) {
                    val peerName = record["name"].orEmpty()
                    val peerId = record["id"].orEmpty()
                    if (peerId.isNotBlank() && peerId != myUserId) {
                        walkieMetaByMac[srcDevice.deviceAddress] = peerName to peerId
                        val updated = _state.value.peers.map { p ->
                            if (p.deviceAddress == srcDevice.deviceAddress) {
                                p.copy(walkieName = peerName, walkieId = peerId, isWalkieApp = true)
                            } else p
                        }.sortedByDescending { it.isWalkieApp }
                        _state.value = _state.value.copy(peers = updated)
                        maybeAutoConnect(updated)
                    }
                }
            }
        )
    }

    private fun startDiscoveryLoop() {
        if (discoveryJob?.isActive == true) return
        discoveryJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                if (hasP2pPermission() && _state.value.isEnabled) {
                    startDiscoveryCycle()
                }
                delay(12_000)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscoveryCycle() {
        val ch = channel ?: return
        val mgr = manager ?: return
        if (!hasP2pPermission()) return

        val req = serviceRequest ?: WifiP2pDnsSdServiceRequest.newInstance().also { serviceRequest = it }
        mgr.clearServiceRequests(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                mgr.addServiceRequest(ch, req, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        mgr.discoverServices(ch, null)
                    }

                    override fun onFailure(reason: Int) {
                        mgr.discoverPeers(ch, null)
                    }
                })
            }

            override fun onFailure(reason: Int) {
                mgr.discoverPeers(ch, null)
            }
        })
        mgr.discoverPeers(ch, null)
    }

    private fun maybeAutoConnect(peers: List<P2pPeerUi>) {
        if (_state.value.isConnected || myUserId.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastAutoConnectAttemptMs < 15_000L) return

        // Only auto-initiate if this peer advertised WalkieTalkie and our ID < peer ID (prevents race)
        val candidate = peers.firstOrNull { p ->
            p.isWalkieApp &&
                p.status == WifiP2pDevice.AVAILABLE &&
                p.walkieId.isNotBlank() &&
                myUserId < p.walkieId
        } ?: return

        lastAutoConnectAttemptMs = now
        connectToDevice(candidate.deviceAddress)
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(deviceAddress: String) {
        val ch = channel ?: return
        val mgr = manager ?: return
        if (!hasP2pPermission() || deviceAddress.isBlank()) return

        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
        }
        _state.value = _state.value.copy(statusText = "Connecting Direct...")
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.value = _state.value.copy(statusText = "Direct invite sent...")
            }

            override fun onFailure(reason: Int) {
                _state.value = _state.value.copy(statusText = "Direct connect retry ($reason)")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun disconnectGroup() {
        val ch = channel ?: return
        val mgr = manager ?: return
        mgr.removeGroup(ch, null)
    }

    fun stop() {
        discoveryJob?.cancel()
        discoveryJob = null
        if (receiverRegistered) {
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        channel = null
    }

    companion object {
        private const val SERVICE_TYPE = "_walkietalkie._udp"
    }
}
