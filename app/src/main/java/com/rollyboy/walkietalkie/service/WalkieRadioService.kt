package com.rollyboy.walkietalkie.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rollyboy.walkietalkie.MainActivity
import com.rollyboy.walkietalkie.R
import com.rollyboy.walkietalkie.audio.WalkieAudioEngine
import com.rollyboy.walkietalkie.data.ProfileRepository
import com.rollyboy.walkietalkie.data.UserProfile
import com.rollyboy.walkietalkie.network.LanRadioEngine
import com.rollyboy.walkietalkie.network.RadioPeer
import com.rollyboy.walkietalkie.network.WifiDirectManager
import com.rollyboy.walkietalkie.network.WifiDirectState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RadioRuntimeState(
    val isServiceRunning: Boolean = false,
    val profile: UserProfile = UserProfile(),
    val peers: List<RadioPeer> = emptyList(),
    val localIpSummary: String = "",
    val wifiDirect: WifiDirectState = WifiDirectState(),
    val isTalking: Boolean = false,
    val activeSpeakerName: String? = null,
    val errorMessage: String? = null
)

object RadioHub {
    private val _state = MutableStateFlow(RadioRuntimeState())
    val state: StateFlow<RadioRuntimeState> = _state.asStateFlow()

    @Volatile
    internal var activeService: WalkieRadioService? = null

    internal fun update(block: (RadioRuntimeState) -> RadioRuntimeState) {
        _state.update(block)
    }

    fun startService(context: Context) {
        val intent = Intent(context, WalkieRadioService::class.java).apply {
            action = WalkieRadioService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun refreshProfile() {
        activeService?.syncFromRepository()
    }

    fun startTalking() {
        activeService?.startTalking()
    }

    fun stopTalking() {
        activeService?.stopTalking()
    }

    fun selectChannel(channel: Int) {
        activeService?.selectChannel(channel)
    }

    fun toggleSpeaker() {
        activeService?.toggleSpeaker()
    }

    fun refreshDirectDiscovery() {
        activeService?.refreshDirectDiscovery()
    }

    fun connectDirectPeer(address: String) {
        activeService?.connectDirectPeer(address)
    }

    fun disconnectDirectGroup() {
        activeService?.disconnectDirectGroup()
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}

class WalkieRadioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var profileRepo: ProfileRepository
    private lateinit var audioEngine: WalkieAudioEngine
    private lateinit var radioEngine: LanRadioEngine
    private lateinit var wifiDirectManager: WifiDirectManager

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        RadioHub.activeService = this
        createNotificationChannel()

        profileRepo = ProfileRepository(this)
        audioEngine = WalkieAudioEngine(this, serviceScope)

        radioEngine = LanRadioEngine(
            context = this,
            scope = serviceScope,
            onAudioReceived = { _, pcm, len ->
                audioEngine.writePlaybackFrame(pcm, len)
            },
            onRemoteTalkEnded = {
                if (profileRepo.profile.value.rogerBeep) {
                    audioEngine.playRogerBeep()
                }
            }
        )

        wifiDirectManager = WifiDirectManager(
            context = this,
            scope = serviceScope,
            onGroupUpdated = { connected, isGo, ownerIp ->
                radioEngine.updateP2pGroup(connected, isGo, ownerIp)
            }
        )

        acquireLocks()
        audioEngine.startPlayback()
        audioEngine.applySpeakerRouting(profileRepo.profile.value.speakerOn)
        radioEngine.start()

        val initial = profileRepo.profile.value
        wifiDirectManager.start(initial.userId, initial.displayName, initial.channel)
        radioEngine.updateIdentity(initial.userId, initial.displayName, initial.channel)

        serviceScope.launch {
            profileRepo.profile.collect { prof ->
                radioEngine.updateIdentity(prof.userId, prof.displayName, prof.channel)
                wifiDirectManager.updateIdentity(prof.userId, prof.displayName, prof.channel)
                audioEngine.applySpeakerRouting(prof.speakerOn)
                RadioHub.update { it.copy(profile = prof, isServiceRunning = true) }
                updateNotification(prof)
            }
        }

        serviceScope.launch {
            radioEngine.peers.collect { list ->
                val ch = profileRepo.profile.value.channel
                val speaker = list.firstOrNull { it.channel == ch && it.isTalking }?.name
                RadioHub.update { it.copy(peers = list, activeSpeakerName = speaker) }
            }
        }

        serviceScope.launch {
            radioEngine.localIpSummary.collect { summary ->
                RadioHub.update { it.copy(localIpSummary = summary) }
            }
        }

        serviceScope.launch {
            wifiDirectManager.state.collect { p2p ->
                RadioHub.update { it.copy(wifiDirect = p2p) }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTalking()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        promoteForeground(profileRepo.profile.value)
        syncFromRepository()
        return START_STICKY
    }

    private fun promoteForeground(prof: UserProfile) {
        val notification = buildNotification(prof)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            val fgType = if (hasMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            startForeground(NOTIFICATION_ID, notification, fgType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    fun syncFromRepository() {
        val prof = profileRepo.profile.value
        radioEngine.updateIdentity(prof.userId, prof.displayName, prof.channel)
        wifiDirectManager.start(prof.userId, prof.displayName, prof.channel)
        wifiDirectManager.updateIdentity(prof.userId, prof.displayName, prof.channel)
        RadioHub.update { it.copy(profile = prof, isServiceRunning = true) }
        updateNotification(prof)
    }

    fun startTalking() {
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            RadioHub.update { it.copy(errorMessage = "Please allow Microphone permission to talk.") }
            return
        }
        if (RadioHub.state.value.isTalking) return

        promoteForeground(profileRepo.profile.value)
        RadioHub.update { it.copy(isTalking = true, errorMessage = null) }
        radioEngine.setTalking(true)
        audioEngine.startRecording(
            playBeep = profileRepo.profile.value.rogerBeep,
            onFrame = { pcm, len ->
                radioEngine.sendAudioFrame(pcm, len)
            },
            onError = { err ->
                RadioHub.update { it.copy(isTalking = false, errorMessage = err) }
                radioEngine.setTalking(false)
            }
        )
    }

    fun stopTalking() {
        if (!RadioHub.state.value.isTalking) return
        audioEngine.stopRecording(playBeep = profileRepo.profile.value.rogerBeep)
        radioEngine.setTalking(false)
        RadioHub.update { it.copy(isTalking = false) }
    }

    fun selectChannel(channel: Int) {
        stopTalking()
        profileRepo.setChannel(channel)
        syncFromRepository()
    }

    fun toggleSpeaker() {
        val next = !profileRepo.profile.value.speakerOn
        profileRepo.setSpeakerOn(next)
        audioEngine.applySpeakerRouting(next)
        RadioHub.update { it.copy(profile = profileRepo.profile.value) }
    }

    fun refreshDirectDiscovery() {
        val prof = profileRepo.profile.value
        wifiDirectManager.start(prof.userId, prof.displayName, prof.channel)
        wifiDirectManager.startDiscoveryCycle()
    }

    fun connectDirectPeer(address: String) {
        wifiDirectManager.connectToDevice(address)
    }

    fun disconnectDirectGroup() {
        wifiDirectManager.disconnectGroup()
    }

    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WalkieTalkie:RadioWakeLock")?.apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L)
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(mode, "WalkieTalkie:WifiLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wakeLock = null
        wifiLock = null
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Walkie Talkie Active Radio",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Walkie Talkie listening even when screen is off"
            setShowBadge(false)
        }
        mgr.createNotificationChannel(ch)
    }

    private fun buildNotification(prof: UserProfile): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, WalkieRadioService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val chText = "Channel ${"%02d".format(prof.channel)}"
        val nameText = prof.displayName.ifBlank { "Radio" }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_microphone)
            .setContentTitle("Walkie Talkie • $chText")
            .setContentText("$nameText (${prof.userId}) • Listening even with screen off")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, "Stop Radio", stopPi)
            .build()
    }

    private fun updateNotification(prof: UserProfile) {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        mgr.notify(NOTIFICATION_ID, buildNotification(prof))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (RadioHub.activeService === this) {
            RadioHub.activeService = null
        }
        RadioHub.update { it.copy(isServiceRunning = false, isTalking = false) }
        radioEngine.stop()
        wifiDirectManager.stop()
        audioEngine.release()
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.rollyboy.walkietalkie.ACTION_START"
        const val ACTION_STOP = "com.rollyboy.walkietalkie.ACTION_STOP"
        private const val CHANNEL_ID = "walkie_radio_channel"
        private const val NOTIFICATION_ID = 4501
    }
}
