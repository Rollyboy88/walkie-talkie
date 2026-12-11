package com.rollyboy.walkietalkie.network

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

data class RadioPeer(
    val id: String,
    val name: String,
    val channel: Int,
    val ip: String,
    val isTalking: Boolean,
    val lastSeenMs: Long
)

class LanRadioEngine(
    context: Context,
    private val scope: CoroutineScope,
    private val onAudioReceived: (senderId: String, pcm: ByteArray, length: Int) -> Unit,
    private val onRemoteTalkEnded: () -> Unit
) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null

    private val peerMap = ConcurrentHashMap<String, RadioPeer>()
    private val lastAudioSeqByPeer = ConcurrentHashMap<String, Int>()
    private val _peers = MutableStateFlow<List<RadioPeer>>(emptyList())
    val peers: StateFlow<List<RadioPeer>> = _peers.asStateFlow()

    private val _localIpSummary = MutableStateFlow("")
    val localIpSummary: StateFlow<String> = _localIpSummary.asStateFlow()

    @Volatile
    private var currentId: String = ""

    @Volatile
    private var currentName: String = ""

    @Volatile
    private var currentChannel: Int = 7

    @Volatile
    private var isTalkingFlag: Boolean = false

    @Volatile
    private var p2pConnected: Boolean = false

    @Volatile
    private var p2pGroupOwner: Boolean = false

    @Volatile
    private var p2pGroupOwnerIp: String = ""

    private var audioSeq: Int = 0
    private var presenceSocket: DatagramSocket? = null
    private var audioSocket: DatagramSocket? = null
    private var heartbeatJob: Job? = null
    private var presenceRxJob: Job? = null
    private var audioRxJob: Job? = null
    private var activeSpeakerId: String? = null
    private var activeSpeakerLastPacketMs: Long = 0L

    private data class LanEndpoint(
        val localAddr: Inet4Address,
        val broadcastAddr: InetAddress?,
        val subnetPrefix: String
    )

    private fun getLanEndpoints(): List<LanEndpoint> {
        val list = mutableListOf<LanEndpoint>()
        val ifaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull()
            ?: return list

        for (iface in ifaces) {
            if (!iface.isUp || iface.isLoopback || iface.isPointToPoint) continue
            val name = iface.name.lowercase()
            if (name.contains("rmnet") ||
                name.contains("ccmni") ||
                name.contains("pdp") ||
                name.contains("clat") ||
                name.contains("tun") ||
                name.contains("ppp")
            ) continue

            for (ia in iface.interfaceAddresses) {
                val addr = ia.address as? Inet4Address ?: continue
                if (ia.networkPrefixLength !in 8..30) continue
                val b = addr.address
                val prefix = "${b[0].toInt() and 0xFF}.${b[1].toInt() and 0xFF}.${b[2].toInt() and 0xFF}"
                list.add(LanEndpoint(addr, ia.broadcast, prefix))
            }
        }
        return list
    }

    fun updateP2pGroup(connected: Boolean, isGroupOwner: Boolean, groupOwnerIp: String) {
        p2pConnected = connected
        p2pGroupOwner = isGroupOwner
        p2pGroupOwnerIp = groupOwnerIp
        scope.launch(Dispatchers.IO) {
            sendPresencePacket("HELLO")
        }
    }

    fun updateIdentity(userId: String, name: String, channel: Int) {
        currentId = userId
        currentName = name
        currentChannel = channel
        scope.launch(Dispatchers.IO) {
            sendPresencePacket("HELLO")
        }
    }

    fun setTalking(talking: Boolean) {
        val wasTalking = isTalkingFlag
        isTalkingFlag = talking
        if (wasTalking != talking) {
            scope.launch(Dispatchers.IO) {
                sendPresencePacket("HELLO")
            }
        }
    }

    fun start() {
        if (heartbeatJob?.isActive == true) return

        runCatching {
            multicastLock = wifiManager?.createMulticastLock("WalkieTalkieLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        presenceRxJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(PRESENCE_PORT))
                }
                presenceSocket = sock
                val buf = ByteArray(2048)
                while (isActive) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val jsonStr = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                    val remoteIp = pkt.address?.hostAddress ?: ""
                    handlePresenceMessage(jsonStr, remoteIp)
                }
            }
        }

        audioRxJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(AUDIO_PORT))
                }
                audioSocket = sock
                val buf = ByteArray(4096)
                while (isActive) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    handleAudioPacket(pkt.data, pkt.length, pkt.address?.hostAddress ?: "")
                }
            }
        }

        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                if (currentName.isNotBlank() && currentId.isNotBlank()) {
                    sendPresencePacket("HELLO")
                }
                pruneExpiredPeers()
                delay(1200)
            }
        }
    }

    fun stop() {
        scope.launch(Dispatchers.IO) {
            runCatching { sendPresencePacket("BYE") }
        }
        heartbeatJob?.cancel()
        presenceRxJob?.cancel()
        audioRxJob?.cancel()
        runCatching { presenceSocket?.close() }
        runCatching { audioSocket?.close() }
        presenceSocket = null
        audioSocket = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
    }

    fun sendAudioFrame(pcm: ByteArray, length: Int) {
        val senderId = currentId
        if (senderId.isBlank() || length <= 0) return

        val headerSize = 4 + 1 + 16 + 4
        val packetBytes = ByteArray(headerSize + length)
        val bb = ByteBuffer.wrap(packetBytes)
        bb.put(MAGIC)
        bb.put(currentChannel.toByte())

        val idBytes = senderId.toByteArray(Charsets.UTF_8)
        val paddedId = ByteArray(16)
        System.arraycopy(idBytes, 0, paddedId, 0, minOf(idBytes.size, 16))
        bb.put(paddedId)

        bb.putInt(audioSeq++)
        bb.put(pcm, 0, length)

        sendRawAudioPacket(packetBytes, currentChannel, excludeIp = null)
    }

    private fun sendRawAudioPacket(packetBytes: ByteArray, targetChannel: Int, excludeIp: String?) {
        val endpoints = getLanEndpoints()
        val targets = peerMap.values
            .filter { it.channel == targetChannel && it.id != currentId && it.ip != excludeIp }
            .map { it.ip }
            .toMutableSet()

        if (p2pConnected && !p2pGroupOwner && p2pGroupOwnerIp.isNotBlank() && p2pGroupOwnerIp != excludeIp) {
            targets.add(p2pGroupOwnerIp)
        }

        for (ep in endpoints) {
            runCatching {
                DatagramSocket(InetSocketAddress(ep.localAddr, 0)).use { sock ->
                    sock.broadcast = true
                    for (ip in targets) {
                        runCatching {
                            val addr = InetAddress.getByName(ip)
                            sock.send(DatagramPacket(packetBytes, packetBytes.size, addr, AUDIO_PORT))
                        }
                    }
                    ep.broadcastAddr?.let { bcast ->
                        runCatching {
                            sock.send(DatagramPacket(packetBytes, packetBytes.size, bcast, AUDIO_PORT))
                        }
                    }
                }
            }
        }
    }

    private fun sendPresencePacket(type: String) {
        if (currentId.isBlank() || currentName.isBlank()) return
        val json = JSONObject().apply {
            put("type", type)
            put("id", currentId)
            put("name", currentName)
            put("channel", currentChannel)
            put("talking", isTalkingFlag)
            put("ts", System.currentTimeMillis())
        }.toString().toByteArray(Charsets.UTF_8)

        val endpoints = getLanEndpoints()
        _localIpSummary.value = endpoints.joinToString(", ") { it.localAddr.hostAddress ?: "" }

        val knownIps = peerMap.values.map { it.ip }.toMutableSet()
        if (p2pConnected && !p2pGroupOwner && p2pGroupOwnerIp.isNotBlank()) {
            knownIps.add(p2pGroupOwnerIp)
        }

        for (ep in endpoints) {
            runCatching {
                DatagramSocket(InetSocketAddress(ep.localAddr, 0)).use { sock ->
                    sock.broadcast = true
                    val targets = linkedSetOf<InetAddress>()
                    ep.broadcastAddr?.let { targets.add(it) }
                    runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
                    runCatching { targets.add(InetAddress.getByName("${ep.subnetPrefix}.1")) }
                    for (ip in knownIps) {
                        runCatching { targets.add(InetAddress.getByName(ip)) }
                    }
                    for (target in targets) {
                        runCatching {
                            sock.send(DatagramPacket(json, json.size, target, PRESENCE_PORT))
                        }
                    }
                }
            }
        }
    }

    private fun handlePresenceMessage(rawJson: String, remoteIp: String) {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        val type = obj.optString("type", "")
        val id = obj.optString("id", "").trim()
        val name = obj.optString("name", "").trim()
        val channel = obj.optInt("channel", 7).coerceIn(1, 16)
        val talking = obj.optBoolean("talking", false)

        if (id.isBlank() || id == currentId) return

        if (type == "BYE") {
            peerMap.remove(id)
            if (activeSpeakerId == id) {
                activeSpeakerId = null
                onRemoteTalkEnded()
            }
            emitPeers()
            return
        }

        if (type == "HELLO" && name.isNotBlank()) {
            val prev = peerMap[id]
            peerMap[id] = RadioPeer(
                id = id,
                name = name,
                channel = channel,
                ip = remoteIp,
                isTalking = talking,
                lastSeenMs = System.currentTimeMillis()
            )
            if (prev?.isTalking == true && !talking && activeSpeakerId == id) {
                activeSpeakerId = null
                onRemoteTalkEnded()
            }
            emitPeers()

            // Relay peer table when acting as Wi-Fi Direct Group Owner so 3+ devices see each other
            if (p2pGroupOwner && prev == null) {
                relayPeerAnnouncement(rawJson, excludeIp = remoteIp)
            }
        }
    }

    private fun relayPeerAnnouncement(rawJson: String, excludeIp: String) {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        val targets = peerMap.values.map { it.ip }.filter { it != excludeIp }.distinct()
        if (targets.isEmpty()) return
        for (ep in getLanEndpoints()) {
            runCatching {
                DatagramSocket(InetSocketAddress(ep.localAddr, 0)).use { sock ->
                    for (ip in targets) {
                        runCatching {
                            sock.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(ip), PRESENCE_PORT))
                        }
                    }
                }
            }
        }
    }

    private fun handleAudioPacket(data: ByteArray, length: Int, remoteIp: String) {
        val headerSize = 4 + 1 + 16 + 4
        if (length <= headerSize) return
        if (data[0] != MAGIC[0] || data[1] != MAGIC[1] || data[2] != MAGIC[2] || data[3] != MAGIC[3]) {
            return
        }
        val channel = data[4].toInt() and 0xFF
        val idBytes = data.copyOfRange(5, 21)
        val zeroIdx = idBytes.indexOf(0.toByte()).let { if (it < 0) 16 else it }
        val senderId = String(idBytes, 0, zeroIdx, Charsets.UTF_8).trim()
        val seq = ByteBuffer.wrap(data, 21, 4).int

        if (senderId.isBlank() || senderId == currentId) return

        // Deduplicate if packet arrived via both unicast & broadcast/relay
        val prevSeq = lastAudioSeqByPeer[senderId]
        if (prevSeq != null && seq == prevSeq) return
        lastAudioSeqByPeer[senderId] = seq

        // Group Owner relays audio frames to other P2P clients on that channel
        if (p2pGroupOwner) {
            sendRawAudioPacket(data.copyOfRange(0, length), channel, excludeIp = remoteIp)
        }

        if (channel != currentChannel) return

        val pcmLen = length - headerSize
        val pcm = data.copyOfRange(headerSize, length)

        activeSpeakerId = senderId
        activeSpeakerLastPacketMs = System.currentTimeMillis()
        peerMap[senderId]?.let { existing ->
            if (!existing.isTalking) {
                peerMap[senderId] = existing.copy(isTalking = true, lastSeenMs = System.currentTimeMillis(), ip = remoteIp)
                emitPeers()
            } else {
                peerMap[senderId] = existing.copy(lastSeenMs = System.currentTimeMillis())
            }
        }

        onAudioReceived(senderId, pcm, pcmLen)
    }

    private fun pruneExpiredPeers() {
        val now = System.currentTimeMillis()
        var changed = false
        val iterator = peerMap.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value.lastSeenMs > PEER_TIMEOUT_MS) {
                iterator.remove()
                changed = true
            }
        }
        if (activeSpeakerId != null && now - activeSpeakerLastPacketMs > 700L) {
            val sid = activeSpeakerId
            activeSpeakerId = null
            if (sid != null) {
                peerMap[sid]?.let {
                    peerMap[sid] = it.copy(isTalking = false)
                    changed = true
                }
            }
            onRemoteTalkEnded()
        }
        if (changed) emitPeers()
    }

    private fun emitPeers() {
        _peers.value = peerMap.values.sortedWith(
            compareByDescending<RadioPeer> { it.isTalking }.thenBy { it.name.lowercase() }
        )
    }

    companion object {
        private const val PRESENCE_PORT = 45678
        private const val AUDIO_PORT = 45679
        private const val PEER_TIMEOUT_MS = 6500L
        private val MAGIC = byteArrayOf('W'.code.toByte(), 'T'.code.toByte(), '0'.code.toByte(), '1'.code.toByte())
    }
}
