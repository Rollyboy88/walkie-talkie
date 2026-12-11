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
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

class WalkieAudioEngine(
    context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioTrack: AudioTrack? = null
    private var recordJob: Job? = null
    private var playbackJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private val jitterQueue = ArrayBlockingQueue<ByteArray>(24)

    @Volatile
    private var speakerOn: Boolean = true

    @Volatile
    var isTransmitting: Boolean = false
        private set

    fun startPlayback() {
        if (audioTrack != null && playbackJob?.isActive == true) return

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES * 8)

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

        playbackJob?.cancel()
        playbackJob = scope.launch(Dispatchers.IO) {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            var prebuffering = true
            while (isActive) {
                if (isTransmitting) {
                    jitterQueue.clear()
                    prebuffering = true
                    delay(20)
                    continue
                }

                if (prebuffering) {
                    // Wait for 2 frames (80ms) before starting stream to absorb Wi-Fi jitter
                    if (jitterQueue.size < 2) {
                        val first = jitterQueue.poll(60, TimeUnit.MILLISECONDS)
                        if (first != null && !isTransmitting) {
                            // Give a tiny window for a second packet to arrive
                            delay(25)
                            prebuffering = false
                            audioTrack?.write(first, 0, first.size)
                        }
                        continue
                    }
                    prebuffering = false
                }

                val frame = jitterQueue.poll(120, TimeUnit.MILLISECONDS)
                if (frame == null) {
                    prebuffering = true
                    continue
                }
                if (!isTransmitting) {
                    runCatching {
                        audioTrack?.write(frame, 0, frame.size)
                    }
                }
            }
        }
    }

    fun applySpeakerRouting(enabled: Boolean) {
        speakerOn = enabled
        runCatching {
            if (enabled) {
                audioManager?.mode = AudioManager.MODE_NORMAL
                audioManager?.isSpeakerphoneOn = true
            } else {
                audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
                audioManager?.isSpeakerphoneOn = false
            }
        }
    }

    fun writePlaybackFrame(pcm: ByteArray, length: Int) {
        if (isTransmitting || length <= 0) return
        if (audioTrack == null) startPlayback()
        val copy = pcm.copyOf(length)
        while (jitterQueue.size >= 14) {
            jitterQueue.poll()
        }
        jitterQueue.offer(copy)
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        playBeep: Boolean,
        onFrame: (ByteArray, Int) -> Unit,
        onError: (String) -> Unit
    ) {
        if (recordJob?.isActive == true) return
        isTransmitting = true
        jitterQueue.clear()
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
        }

        recordJob = scope.launch(Dispatchers.IO) {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            if (playBeep) {
                playStartChirp()
                delay(70)
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_BYTES * 6)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            }.getOrElse {
                isTransmitting = false
                runCatching { audioTrack?.play() }
                onError("Microphone unavailable: ${it.message}")
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                isTransmitting = false
                runCatching { audioTrack?.play() }
                onError("Could not initialize microphone.")
                return@launch
            }

            var ns: NoiseSuppressor? = null
            var aec: AcousticEchoCanceler? = null
            var agc: AutomaticGainControl? = null
            runCatching {
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                }
            }
            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                }
            }
            runCatching {
                if (AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(recorder.audioSessionId)?.apply { enabled = true }
                }
            }

            val buf = ByteArray(FRAME_BYTES)
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        onFrame(buf.copyOf(read), read)
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { ns?.release() }
                runCatching { aec?.release() }
                runCatching { agc?.release() }
                runCatching { recorder.release() }
            }
        }
    }

    fun stopRecording(playBeep: Boolean) {
        recordJob?.cancel()
        recordJob = null
        scope.launch(Dispatchers.Main) {
            if (playBeep) playRogerBeep()
            delay(140)
            jitterQueue.clear()
            isTransmitting = false
            runCatching { audioTrack?.play() }
        }
    }

    fun playStartChirp() {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 40)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 65)
        }
    }

    fun playRogerBeep() {
        if (isTransmitting) return
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 40)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 95)
        }
    }

    fun release() {
        recordJob?.cancel()
        playbackJob?.cancel()
        jitterQueue.clear()
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_BYTES = 1280 // 40ms @ 16kHz 16-bit mono
    }
}
