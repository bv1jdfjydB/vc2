package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.service.FirestoreService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Single-instance Media3 ExoPlayer controller for chat voice messages.
 * Supports https/http/file/content URIs, inline Base64 data:audio/... URIs,
 * and free Firestore media_chunks (`fbmedia://...`) with local disk caching.
 */
class VoiceMessagePlayerManager(context: Context) {
    private val appContext = context.applicationContext
    private var exoPlayer: ExoPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var resolveJob: Job? = null

    private val _activeMessageId = MutableStateFlow<String?>(null)
    val activeMessageId: StateFlow<String?> = _activeMessageId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _totalDurationMs = MutableStateFlow(0L)
    val totalDurationMs: StateFlow<Long> = _totalDurationMs.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlayingNow: Boolean) {
            _isPlaying.value = isPlayingNow
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            if (playbackState == Player.STATE_READY && player.duration > 0L) {
                _totalDurationMs.value = player.duration
            } else if (playbackState == Player.STATE_ENDED) {
                _isPlaying.value = false
                _currentPositionMs.value = 0L
                player.seekTo(0L)
                player.pause()
                _activeMessageId.value = null
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "ExoPlayer voice playback error: ${error.errorCodeName}", error)
            _playbackError.value = "تعذر تشغيل الرسالة الصوتية"
            _isPlaying.value = false
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        return ExoPlayer.Builder(appContext).build().apply {
            addListener(playerListener)
            playbackParameters = PlaybackParameters(_playbackSpeed.value)
            exoPlayer = this
        }
    }

    fun togglePlayPause(messageId: String, audioUrl: String, fallbackDurationMs: Long = 0L) {
        val raw = audioUrl.trim()
        if (raw.isBlank()) {
            _playbackError.value = "رابط الملف الصوتي غير متوفر"
            return
        }
        _playbackError.value = null
        val player = ensurePlayer()
        if (_activeMessageId.value == messageId && resolveJob?.isActive != true) {
            player.playbackParameters = PlaybackParameters(_playbackSpeed.value)
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.play()
            }
            return
        }

        resolveJob?.cancel()
        player.stop()
        player.clearMediaItems()
        _activeMessageId.value = messageId
        _currentPositionMs.value = 0L
        _totalDurationMs.value = fallbackDurationMs.coerceAtLeast(0L)

        if (raw.startsWith("data:audio/", ignoreCase = true) ||
            raw.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
        ) {
            resolveJob = scope.launch {
                val resolvedUri = resolveToPlayableUri(messageId, raw)
                if (_activeMessageId.value != messageId) return@launch
                if (resolvedUri.isNullOrBlank()) {
                    _playbackError.value = "تعذر تحميل الملف الصوتي"
                    _activeMessageId.value = null
                    _isPlaying.value = false
                    return@launch
                }
                startPlaybackUri(player, resolvedUri)
            }
        } else {
            startPlaybackUri(player, raw)
        }
    }

    private fun startPlaybackUri(player: ExoPlayer, uriString: String) {
        player.setMediaItem(MediaItem.fromUri(uriString))
        player.playbackParameters = PlaybackParameters(_playbackSpeed.value)
        player.prepare()
        player.playWhenReady = true
    }

    private suspend fun resolveToPlayableUri(messageId: String, raw: String): String? = withContext(Dispatchers.IO) {
        val cacheDir = File(appContext.cacheDir, "voice_cache").apply { if (!exists()) mkdirs() }
        if (raw.startsWith("data:audio/", ignoreCase = true)) {
            val safeName = messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "voice" }
            val cachedFile = File(cacheDir, "${safeName}_inline.m4a")
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                return@withContext Uri.fromFile(cachedFile).toString()
            }
            return@withContext try {
                val commaIdx = raw.indexOf(',')
                if (commaIdx == -1) return@withContext null
                val bytes = Base64.decode(raw.substring(commaIdx + 1), Base64.DEFAULT)
                if (bytes.isEmpty()) return@withContext null
                FileOutputStream(cachedFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                }
                Uri.fromFile(cachedFile).toString()
            } catch (e: Exception) {
                Log.e(TAG, "Failed decoding inline audio URI", e)
                null
            }
        }

        if (raw.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
            val mediaId = raw.removePrefix(PostMediaHelper.FBMEDIA_SCHEME_PREFIX).trim()
            if (mediaId.isBlank()) return@withContext null
            val safeMediaId = mediaId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val cachedFile = File(cacheDir, "$safeMediaId.m4a")
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                return@withContext Uri.fromFile(cachedFile).toString()
            }
            val bytes = FirestoreService.getInstance(appContext).downloadMediaBlobBytes(mediaId)
                ?: return@withContext null
            return@withContext try {
                FileOutputStream(cachedFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                }
                Uri.fromFile(cachedFile).toString()
            } catch (e: Exception) {
                Log.e(TAG, "Failed caching Firestore voice chunks for $mediaId", e)
                null
            }
        }

        raw
    }

    fun seekTo(messageId: String, positionMs: Long) {
        val player = exoPlayer ?: return
        if (_activeMessageId.value != messageId) return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _currentPositionMs.value = clamped
    }

    fun setSpeed(speed: Float) {
        val normalized = when {
            speed >= 1.9f -> 2.0f
            speed >= 1.4f -> 1.5f
            speed >= 1.15f -> 1.25f
            else -> 1.0f
        }
        _playbackSpeed.value = normalized
        exoPlayer?.playbackParameters = PlaybackParameters(normalized)
    }

    fun cycleSpeed(): Float {
        val next = when (_playbackSpeed.value) {
            1.0f -> 1.25f
            1.25f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        setSpeed(next)
        return next
    }

    fun refreshProgress() {
        val player = exoPlayer ?: return
        if (_activeMessageId.value != null) {
            _currentPositionMs.value = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) {
                _totalDurationMs.value = player.duration
            }
        }
    }

    fun stop() {
        resolveJob?.cancel()
        exoPlayer?.stop()
        _isPlaying.value = false
        _activeMessageId.value = null
        _currentPositionMs.value = 0L
    }

    fun release() {
        resolveJob?.cancel()
        scope.cancel()
        try {
            exoPlayer?.removeListener(playerListener)
            exoPlayer?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing ExoPlayer", e)
        } finally {
            exoPlayer = null
            _isPlaying.value = false
            _activeMessageId.value = null
            _currentPositionMs.value = 0L
            _totalDurationMs.value = 0L
        }
    }

    companion object {
        private const val TAG = "VoiceMessagePlayer"
        val SPEED_STEPS = listOf(1.0f, 1.25f, 1.5f, 2.0f)

        fun formatSpeedLabel(speed: Float): String = when {
            speed >= 1.9f -> "2x"
            speed >= 1.4f -> "1.5x"
            speed >= 1.15f -> "1.25x"
            else -> "1x"
        }
    }
}
