package com.rollyboy.walkietalkie.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rollyboy.walkietalkie.audio.WalkieAudioEngine
import com.rollyboy.walkietalkie.data.ProfileRepository
import com.rollyboy.walkietalkie.data.UserProfile
import com.rollyboy.walkietalkie.network.LanRadioEngine
import com.rollyboy.walkietalkie.network.RadioPeer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalkieUiState(
    val profile: UserProfile = UserProfile(),
    val channelPeers: List<RadioPeer> = emptyList(),
    val allPeers: List<RadioPeer> = emptyList(),
    val localIpSummary: String = "",
    val isTalking: Boolean = false,
    val activeSpeakerName: String? = null,
    val showMembersSheet: Boolean = false,
    val showChannelsSheet: Boolean = false,
    val showSettings: Boolean = false,
    val statusMessage: String? = null
) {
    val onlineCount: Int get() = 1 + channelPeers.size
}

class WalkieViewModel(application: Application) : AndroidViewModel(application) {

    private val profileRepo = ProfileRepository(application)
    private val audioEngine = WalkieAudioEngine(application, viewModelScope)

    private val radioEngine = LanRadioEngine(
        context = application,
        scope = viewModelScope,
        onAudioReceived = { _, pcm, len ->
            audioEngine.writePlaybackFrame(pcm, len)
        },
        onRemoteTalkEnded = {
            if (profileRepo.profile.value.rogerBeep) {
                audioEngine.playRogerBeep()
            }
        }
    )

    private val _uiState = MutableStateFlow(WalkieUiState(profile = profileRepo.profile.value))
    val uiState: StateFlow<WalkieUiState> = _uiState.asStateFlow()

    init {
        audioEngine.startPlayback()
        audioEngine.applySpeakerRouting(profileRepo.profile.value.speakerOn)
        radioEngine.start()

        viewModelScope.launch {
            profileRepo.profile.collect { prof ->
                radioEngine.updateIdentity(prof.userId, prof.displayName, prof.channel)
                audioEngine.applySpeakerRouting(prof.speakerOn)
                updatePeersSnapshot(radioEngine.peers.value, prof)
            }
        }

        viewModelScope.launch {
            radioEngine.peers.collect { all ->
                updatePeersSnapshot(all, profileRepo.profile.value)
            }
        }

        viewModelScope.launch {
            radioEngine.localIpSummary.collect { summary ->
                _uiState.update { it.copy(localIpSummary = summary) }
            }
        }
    }

    private fun updatePeersSnapshot(all: List<RadioPeer>, prof: UserProfile) {
        val onChannel = all.filter { it.channel == prof.channel }
        val speaker = onChannel.firstOrNull { it.isTalking }?.name
        _uiState.update {
            it.copy(
                profile = prof,
                allPeers = all,
                channelPeers = onChannel,
                activeSpeakerName = speaker
            )
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun saveProfile(name: String, userId: String, rogerBeep: Boolean) {
        profileRepo.saveProfile(name, userId, rogerBeep)
    }

    fun generateUserId(): String = profileRepo.generateUserId()

    fun selectChannel(channel: Int) {
        stopTalking()
        profileRepo.setChannel(channel)
        _uiState.update { it.copy(showChannelsSheet = false) }
    }

    fun toggleSpeaker() {
        val next = !profileRepo.profile.value.speakerOn
        profileRepo.setSpeakerOn(next)
        audioEngine.applySpeakerRouting(next)
    }

    fun startTalking() {
        if (!hasMicPermission()) {
            _uiState.update { it.copy(statusMessage = "Please allow Microphone permission to talk.") }
            return
        }
        if (_uiState.value.isTalking) return
        _uiState.update { it.copy(isTalking = true, statusMessage = null) }
        radioEngine.setTalking(true)
        audioEngine.startRecording(
            playBeep = profileRepo.profile.value.rogerBeep,
            onFrame = { pcm, len ->
                radioEngine.sendAudioFrame(pcm, len)
            },
            onError = { err ->
                _uiState.update { it.copy(isTalking = false, statusMessage = err) }
                radioEngine.setTalking(false)
            }
        )
    }

    fun stopTalking() {
        if (!_uiState.value.isTalking) return
        audioEngine.stopRecording(playBeep = profileRepo.profile.value.rogerBeep)
        radioEngine.setTalking(false)
        _uiState.update { it.copy(isTalking = false) }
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

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    fun dismissStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        stopTalking()
        radioEngine.stop()
        audioEngine.release()
        super.onCleared()
    }
}
