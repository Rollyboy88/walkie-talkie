package com.rollyboy.walkietalkie.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WalkieAudioEngine(
    context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioTrack: AudioTrack? = null
    private var recordJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    @Volatile
    private var speakerOn: Boolean = true

    fun startPlayback() {
        if (audioTrack != null) return
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES * 4)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build().apply {
                play()
            }
        applySpeakerRouting(speakerOn)
    }

    fun applySpeakerRouting(enabled: Boolean) {
        speakerOn = enabled
        runCatching {
            audioManager?.mode = if (enabled) AudioManager.MODE_NORMAL else AudioManager.MODE_IN_COMMUNICATION
            audioManager?.isSpeakerphoneOn = enabled
        }
    }

    fun writePlaybackFrame(pcm: ByteArray, length: Int) {
        if (audioTrack == null) startPlayback()
        runCatching {
            audioTrack?.write(pcm, 0, length)
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        playBeep: Boolean,
        onFrame: (ByteArray, Int) -> Unit,
        onError: (String) -> Unit
    ) {
        if (recordJob?.isActive == true) return
        if (playBeep) playStartChirp()

        recordJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_BYTES * 4)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            }.getOrElse {
                onError("Microphone unavailable: ${it.message}")
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                onError("Could not initialize microphone.")
                return@launch
            }

            val buf = ByteArray(FRAME_BYTES)
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        onFrame(buf, read)
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
    }

    fun stopRecording(playBeep: Boolean) {
        recordJob?.cancel()
        recordJob = null
        if (playBeep) playRogerBeep()
    }

    fun playStartChirp() {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
        }
    }

    fun playRogerBeep() {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 110)
        }
    }

    fun release() {
        recordJob?.cancel()
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_BYTES = 640 // 20ms @ 16kHz 16-bit mono
    }
}
