package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared Media3 SimpleCache & ExoPlayer factory for Reels, Feed Videos, Stories, and Chat Videos.
 * Supports disk caching (150 MB LRU) and prefetches upcoming Reel video segments in the background.
 */
@OptIn(UnstableApi::class)
object Media3VideoCacheManager {
    private const val TAG = "Media3VideoCache"
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L
    private const val DEFAULT_PREFETCH_BYTES = 2L * 1024L * 1024L

    @Volatile
    private var simpleCache: SimpleCache? = null

    private fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, "media3_video_cache").apply {
                    if (!exists()) mkdirs()
                }
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun getCacheDataSourceFactory(context: Context): CacheDataSource.Factory {
        val appContext = context.applicationContext
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        val upstreamFactory = DefaultDataSource.Factory(appContext, httpFactory)

        return CacheDataSource.Factory()
            .setCache(getCache(appContext))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun buildExoPlayer(
        context: Context,
        loop: Boolean = true
    ): ExoPlayer {
        val cacheFactory = getCacheDataSourceFactory(context)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 600, 1_200)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }
    }

    /**
     * Prefetches the first ~2MB of a remote HTTPS video into SimpleCache so swiping to the next Reel starts instantly.
     */
    suspend fun prefetchVideo(
        context: Context,
        rawUrl: String,
        bytesToPrefetch: Long = DEFAULT_PREFETCH_BYTES
    ) = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() ||
            (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true))
        ) {
            return@withContext
        }
        try {
            val cacheDataSource = getCacheDataSourceFactory(context).createDataSourceForDownloading()
            val dataSpec = DataSpec.Builder()
                .setUri(Uri.parse(trimmed))
                .setLength(bytesToPrefetch)
                .build()
            val writer = CacheWriter(cacheDataSource, dataSpec, null, null)
            writer.cache()
            Log.d(TAG, "Prefetched $bytesToPrefetch bytes for reel: $trimmed")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Reel prefetch skipped for $trimmed: ${e.message}")
        }
    }
}
