package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.util.Media3VideoCacheManager
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun Media3VideoPlayer(
    videoUri: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    useController: Boolean = false,
    cropToFill: Boolean = false,
    loop: Boolean = true,
    isMuted: Boolean = false,
    playbackSpeed: Float = 1f,
    seekToMs: Long? = null,
    onProgressUpdate: ((currentPositionMs: Long, totalDurationMs: Long) -> Unit)? = null,
    onFirstFrameRendered: () -> Unit = {},
    onPlaybackError: () -> Unit = {}
) {
    val context = LocalContext.current
    val resolvedResizeMode = if (cropToFill) {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    } else {
        AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val player = remember(videoUri) {
        Media3VideoCacheManager.buildExoPlayer(context, loop = loop).apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                onFirstFrameRendered()
            }

            override fun onPlayerError(error: PlaybackException) {
                onPlaybackError()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isPlaying) {
        player.playWhenReady = isPlaying
        if (isPlaying) {
            player.play()
        } else {
            player.pause()
        }
    }

    LaunchedEffect(player, isMuted) {
        player.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(player, playbackSpeed) {
        player.setPlaybackSpeed(playbackSpeed.coerceIn(0.5f, 2.0f))
    }

    LaunchedEffect(player, seekToMs) {
        if (seekToMs != null && seekToMs >= 0L) {
            player.seekTo(seekToMs)
        }
    }

    LaunchedEffect(player, isPlaying, onProgressUpdate) {
        if (onProgressUpdate != null) {
            while (true) {
                val duration = player.duration.takeIf { it > 0L } ?: 0L
                val position = player.currentPosition.coerceAtLeast(0L)
                onProgressUpdate(position, duration)
                delay(150L)
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                this.useController = useController
                this.resizeMode = resolvedResizeMode
            }
        },
        update = { view ->
            if (view.player != player) {
                view.player = player
            }
            view.useController = useController
            view.resizeMode = resolvedResizeMode
        },
        modifier = modifier
    )
}
