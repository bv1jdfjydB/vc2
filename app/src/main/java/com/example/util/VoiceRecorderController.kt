package com.example.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.util.UUID

data class RecordedVoiceClip(
    val file: File,
    val durationMs: Long,
    val waveform: List<Int>
)

/**
 * Real MediaRecorder wrapper configured for AAC/M4A at 64 kbps mono,
 * 1s minimum and 5min maximum duration, with live maxAmplitude sampling.
 */
class VoiceRecorderController(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private val rawSamples = mutableListOf<Int>()

    var isRecording: Boolean = false
        private set

    fun startRecording(onMaxDurationReached: () -> Unit = {}): Result<Unit> {
        if (isRecording) return Result.success(Unit)
        val profiles = listOf(
            AUDIO_SAMPLE_RATE_HZ to AUDIO_BITRATE_BPS,
            FALLBACK_SAMPLE_RATE_HZ to FALLBACK_BITRATE_BPS
        )
        var lastException: Exception? = null
        val recDir = File(context.cacheDir, "voice_recordings").apply { if (!exists()) mkdirs() }

        for ((sampleRate, bitRate) in profiles) {
            val file = File(recDir, "voice_${UUID.randomUUID().toString().take(12)}.m4a")
            var mediaRecorder: MediaRecorder? = null
            try {
                mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context.applicationContext)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }

                mediaRecorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(bitRate)
                    setAudioSamplingRate(sampleRate)
                    setAudioChannels(AUDIO_CHANNELS_MONO)
                    setMaxDuration(MAX_DURATION_MS)
                    setOutputFile(file.absolutePath)
                    setOnInfoListener { _, what, _ ->
                        if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                            onMaxDurationReached()
                        }
                    }
                    prepare()
                    start()
                }

                recorder = mediaRecorder
                outputFile = file
                startTimeMs = System.currentTimeMillis()
                rawSamples.clear()
                isRecording = true
                return Result.success(Unit)
            } catch (e: Exception) {
                lastException = e
                Log.w(TAG, "MediaRecorder profile ${sampleRate}Hz/${bitRate}bps failed: ${e.message}")
                try {
                    mediaRecorder?.reset()
                    mediaRecorder?.release()
                } catch (_: Exception) {}
                file.delete()
            }
        }

        Log.e(TAG, "All MediaRecorder profiles failed to start", lastException)
        cleanupInternal(deleteFile = true)
        return Result.failure(lastException ?: IllegalStateException("تعذر تشغيل المسجل الصوتي."))
    }

    /**
     * Samples the current microphone amplitude scaled to 5..100 for live waveform rendering.
     */
    fun sampleAmplitudePercent(): Int {
        val currentRecorder = recorder ?: return 8
        return try {
            val amp = currentRecorder.maxAmplitude.coerceIn(0, 32767)
            val normalized = ((amp / 32767.0) * 95.0 + 5.0).toInt().coerceIn(5, 100)
            rawSamples.add(normalized)
            normalized
        } catch (_: Exception) {
            8
        }
    }

    fun currentElapsedMs(): Long {
        if (!isRecording || startTimeMs <= 0L) return 0L
        return (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
    }

    /**
     * Stops recording and returns the clip if it meets minimum 1 second duration.
     * Deletes the temp file and returns failure if shorter than 1 second.
     */
    fun stopRecording(): Result<RecordedVoiceClip> {
        val currentRecorder = recorder
        val file = outputFile
        val elapsedMs = if (startTimeMs > 0L) (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L) else 0L

        try {
            currentRecorder?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "MediaRecorder.stop failed (short recording): ${e.message}")
        } finally {
            try {
                currentRecorder?.reset()
                currentRecorder?.release()
            } catch (_: Exception) {}
            recorder = null
            isRecording = false
            startTimeMs = 0L
        }

        if (file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            outputFile = null
            return Result.failure(IllegalStateException("فشل حفظ التسجيل الصوتي."))
        }

        if (elapsedMs < MIN_DURATION_MS) {
            file.delete()
            outputFile = null
            return Result.failure(IllegalArgumentException("التسجيل قصير جداً (الحد الأدنى ثانية واحدة)."))
        }

        val clampedDuration = elapsedMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS.toLong())
        val normalizedWaveform = downsampleWaveform(rawSamples, TARGET_WAVEFORM_BARS)
        outputFile = null
        rawSamples.clear()
        return Result.success(
            RecordedVoiceClip(
                file = file,
                durationMs = clampedDuration,
                waveform = normalizedWaveform
            )
        )
    }

    fun cancelRecording() {
        cleanupInternal(deleteFile = true)
    }

    fun release() {
        cleanupInternal(deleteFile = true)
    }

    private fun cleanupInternal(deleteFile: Boolean) {
        try {
            if (isRecording) {
                recorder?.stop()
            }
        } catch (_: Exception) {}
        try {
            recorder?.reset()
            recorder?.release()
        } catch (_: Exception) {}
        recorder = null
        isRecording = false
        startTimeMs = 0L
        rawSamples.clear()
        if (deleteFile) {
            outputFile?.delete()
        }
        outputFile = null
    }

    companion object {
        private const val TAG = "VoiceRecorderController"
        const val AUDIO_BITRATE_BPS = 64_000
        const val AUDIO_SAMPLE_RATE_HZ = 44_100
        const val FALLBACK_BITRATE_BPS = 32_000
        const val FALLBACK_SAMPLE_RATE_HZ = 16_000
        const val AUDIO_CHANNELS_MONO = 1
        const val MIN_DURATION_MS = 1_000L
        const val MAX_DURATION_MS = 300_000 // 5 minutes
        const val TARGET_WAVEFORM_BARS = 32

        fun downsampleWaveform(samples: List<Int>, targetBars: Int = TARGET_WAVEFORM_BARS): List<Int> {
            if (samples.isEmpty()) return List(targetBars) { 25 }
            if (samples.size <= targetBars) return samples.map { it.coerceIn(5, 100) }
            val result = ArrayList<Int>(targetBars)
            val step = samples.size.toFloat() / targetBars.toFloat()
            for (i in 0 until targetBars) {
                val start = (i * step).toInt().coerceIn(0, samples.lastIndex)
                val end = (((i + 1) * step).toInt()).coerceIn(start + 1, samples.size)
                val avg = samples.subList(start, end).average().toInt().coerceIn(5, 100)
                result.add(avg)
            }
            return result
        }
    }
}
