package com.rollyboy.walkietalkie.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val channel: Int = 7,
    val speakerOn: Boolean = true,
    val rogerBeep: Boolean = true
) {
    val isConfigured: Boolean get() = displayName.isNotBlank()
}

class ProfileRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    init {
        if (_profile.value.userId.isBlank()) {
            val id = generateUserId()
            prefs.edit().putString(KEY_USER_ID, id).apply()
            _profile.value = _profile.value.copy(userId = id)
        }
    }

    private fun loadProfile(): UserProfile {
        return UserProfile(
            userId = prefs.getString(KEY_USER_ID, "") ?: "",
            displayName = prefs.getString(KEY_DISPLAY_NAME, "") ?: "",
            channel = prefs.getInt(KEY_CHANNEL, 7).coerceIn(1, 16),
            speakerOn = prefs.getBoolean(KEY_SPEAKER_ON, true),
            rogerBeep = prefs.getBoolean(KEY_ROGER_BEEP, true)
        )
    }

    fun saveProfile(
        displayName: String,
        userId: String = _profile.value.userId,
        rogerBeep: Boolean = _profile.value.rogerBeep
    ) {
        val cleanName = displayName.trim().take(20)
        val cleanId = userId.trim().uppercase().ifBlank { generateUserId() }.take(12)
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, cleanName)
            .putString(KEY_USER_ID, cleanId)
            .putBoolean(KEY_ROGER_BEEP, rogerBeep)
            .apply()
        _profile.value = loadProfile()
    }

    fun setChannel(channel: Int) {
        val valid = channel.coerceIn(1, 16)
        prefs.edit().putInt(KEY_CHANNEL, valid).apply()
        _profile.value = _profile.value.copy(channel = valid)
    }

    fun setSpeakerOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPEAKER_ON, enabled).apply()
        _profile.value = _profile.value.copy(speakerOn = enabled)
    }

    fun generateUserId(): String {
        val num = 1000 + SecureRandom().nextInt(9000)
        return "WT-$num"
    }

    companion object {
        private const val PREFS_NAME = "walkie_talkie_prefs"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_CHANNEL = "channel"
        private const val KEY_SPEAKER_ON = "speaker_on"
        private const val KEY_ROGER_BEEP = "roger_beep"
    }
}
