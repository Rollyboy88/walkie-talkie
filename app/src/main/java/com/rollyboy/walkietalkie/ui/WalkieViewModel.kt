package com.rollyboy.walkietalkie.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rollyboy.walkietalkie.data.ProfileRepository
import com.rollyboy.walkietalkie.data.UserProfile
import com.rollyboy.walkietalkie.network.RadioPeer
import com.rollyboy.walkietalkie.network.WifiDirectState
import com.rollyboy.walkietalkie.service.RadioHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalkieUiState(
    val profile: UserProfile = UserProfile(),
    val channelPeers: List<RadioPeer> = emptyList(),
    val allPeers: List<RadioPeer> = emptyList(),
    val localIpSummary: String = "",
    val wifiDirect: WifiDirectState = WifiDirectState(),
    val isTalking: Boolean = false,
    val activeSpeakerName: String? = null,
    val showMembersSheet: Boolean = false,
    val showChannelsSheet: Boolean = false,
    val showDirectSheet: Boolean = false,
    val showSettings: Boolean = false,
    val statusMessage: String? = null
) {
    val onlineCount: Int get() = 1 + channelPeers.size
}

class WalkieViewModel(application: Application) : AndroidViewModel(application) {

    private val profileRepo = ProfileRepository(application)

    private val _uiState = MutableStateFlow(WalkieUiState(profile = profileRepo.profile.value))
    val uiState: StateFlow<WalkieUiState> = _uiState.asStateFlow()

    init {
        if (profileRepo.profile.value.isConfigured) {
            RadioHub.startService(application)
        }

        viewModelScope.launch {
            combine(profileRepo.profile, RadioHub.state) { prof, hub ->
                prof to hub
            }.collect { (prof, hub) ->
                val onChannel = hub.peers.filter { it.channel == prof.channel }
                val speaker = onChannel.firstOrNull { it.isTalking }?.name
                _uiState.update {
                    it.copy(
                        profile = prof,
                        allPeers = hub.peers,
                        channelPeers = onChannel,
                        localIpSummary = hub.localIpSummary,
                        wifiDirect = hub.wifiDirect,
                        isTalking = hub.isTalking,
                        activeSpeakerName = speaker,
                        statusMessage = hub.errorMessage
                    )
                }
            }
        }
    }

    fun ensureServiceRunning() {
        if (profileRepo.profile.value.isConfigured) {
            RadioHub.startService(getApplication())
            RadioHub.refreshProfile()
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasP2pPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredRuntimePermissions(): Array<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }.toTypedArray()

    fun saveProfile(name: String, userId: String, rogerBeep: Boolean) {
        profileRepo.saveProfile(name, userId, rogerBeep)
        RadioHub.startService(getApplication())
        RadioHub.refreshProfile()
    }

    fun generateUserId(): String = profileRepo.generateUserId()

    fun selectChannel(channel: Int) {
        profileRepo.setChannel(channel)
        RadioHub.selectChannel(channel)
        _uiState.update { it.copy(showChannelsSheet = false) }
    }

    fun toggleSpeaker() {
        if (RadioHub.activeService != null) {
            RadioHub.toggleSpeaker()
        } else {
            profileRepo.setSpeakerOn(!profileRepo.profile.value.speakerOn)
        }
    }

    fun startTalking() {
        ensureServiceRunning()
        if (!hasMicPermission()) {
            _uiState.update { it.copy(statusMessage = "Please allow Microphone permission to talk.") }
            return
        }
        RadioHub.startTalking()
    }

    fun stopTalking() {
        RadioHub.stopTalking()
    }

    fun refreshDirectDiscovery() {
        ensureServiceRunning()
        RadioHub.refreshDirectDiscovery()
    }

    fun connectDirectPeer(deviceAddress: String) {
        RadioHub.connectDirectPeer(deviceAddress)
    }

    fun disconnectDirectGroup() {
        RadioHub.disconnectDirectGroup()
    }

    fun openMembersSheet() {
        _uiState.update { it.copy(showMembersSheet = true) }
    }

    fun closeMembersSheet() {
        _uiState.update { it.copy(showMembersSheet = false) }
    }

    fun openChannelsSheet() {
        _uiState.update { it.copy(showChannelsSheet = true) }
    }

    fun closeChannelsSheet() {
        _uiState.update { it.copy(showChannelsSheet = false) }
    }

    fun openDirectSheet() {
        refreshDirectDiscovery()
        _uiState.update { it.copy(showDirectSheet = true) }
    }

    fun closeDirectSheet() {
        _uiState.update { it.copy(showDirectSheet = false) }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    fun dismissStatusMessage() {
        RadioHub.clearError()
        _uiState.update { it.copy(statusMessage = null) }
    }
}
