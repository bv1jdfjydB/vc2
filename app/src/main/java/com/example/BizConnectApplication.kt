package com.example

import android.app.Application
import android.net.Uri
import android.util.Base64
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import com.example.security.AppCheckInstaller
import com.example.service.CallNotificationHelper
import com.example.service.FirestoreService
import com.example.util.PostMediaHelper
import com.example.worker.BackgroundNotificationScheduler
import com.example.worker.EphemeralCleanupScheduler
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.FileOutputStream

class BizConnectApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        initFirebase()
        CallNotificationHelper.ensureChannels(this)
        scheduleEphemeralCleanup()
        scheduleBackgroundNotifications()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(DataUriFetcher.Factory())
                add(FbMediaFetcher.Factory(applicationContext))
            }
            .crossfade(true)
            .build()
    }

    private fun scheduleEphemeralCleanup() {
        try {
            EphemeralCleanupScheduler.schedulePeriodicCleanup(this)
            EphemeralCleanupScheduler.triggerImmediateCleanup(this)
        } catch (e: Exception) {
            Log.e("BizConnectApplication", "Failed to schedule WorkManager ephemeral cleanup", e)
        }
    }

    private fun scheduleBackgroundNotifications() {
        try {
            BackgroundNotificationScheduler.schedulePeriodicSync(this)
        } catch (e: Exception) {
            Log.e("BizConnectApplication", "Failed to schedule background notification WorkManager sync", e)
        }
    }

    private fun initFirebase() {
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                val app = FirebaseApp.initializeApp(this)
                if (app != null) {
                    Log.d("BizConnectApplication", "FirebaseApp initialized: ${app.options.projectId}")
                    AppCheckInstaller.install()
                } else {
                    Log.w("BizConnectApplication", "FirebaseApp.initializeApp returned null; check google-services.json")
                }
            } else {
                Log.d("BizConnectApplication", "FirebaseApp already initialized")
                AppCheckInstaller.install()
            }
        } catch (e: Exception) {
            Log.e("BizConnectApplication", "Firebase initialization failed", e)
        }
    }

    private class DataUriFetcher(
        private val data: Uri,
        private val options: Options
    ) : Fetcher {
        override suspend fun fetch(): FetchResult {
            val raw = data.toString()
            val commaIndex = raw.indexOf(',')
            require(commaIndex != -1) { "Invalid data URI" }
            val header = raw.substring(5, commaIndex)
            val mimeType = header.substringBefore(';').ifBlank { "image/jpeg" }
            val isBase64 = header.contains(";base64", ignoreCase = true)
            val payload = raw.substring(commaIndex + 1).trim()
            val bytes = if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                Uri.decode(payload).toByteArray(Charsets.UTF_8)
            }
            val buffer = Buffer().write(bytes)
            return SourceResult(
                source = ImageSource(source = buffer, context = options.context),
                mimeType = mimeType,
                dataSource = DataSource.MEMORY
            )
        }

        class Factory : Fetcher.Factory<Uri> {
            override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
                return if (data.scheme.equals("data", ignoreCase = true)) {
                    DataUriFetcher(data, options)
                } else {
                    null
                }
            }
        }
    }

    private class FbMediaFetcher(
        private val appContext: android.content.Context,
        private val data: Uri
    ) : Fetcher {
        override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
            val raw = data.toString().trim()
            val mediaId = raw.removePrefix(PostMediaHelper.FBMEDIA_SCHEME_PREFIX).trim()
            require(mediaId.isNotBlank()) { "Empty fbmedia URI" }
            val safeId = mediaId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val cacheDir = File(appContext.cacheDir, "fbmedia_img_cache").apply {
                if (!exists()) mkdirs()
            }
            val cacheFile = File(cacheDir, "$safeId.bin")
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return@withContext SourceResult(
                    source = ImageSource(file = cacheFile.toOkioPath(), diskCacheKey = safeId),
                    mimeType = null,
                    dataSource = DataSource.DISK
                )
            }
            val bytes = FirestoreService.getInstance(appContext).downloadMediaBlobBytes(mediaId)
                ?: throw IllegalStateException("Media blob not found for $mediaId")
            FileOutputStream(cacheFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            SourceResult(
                source = ImageSource(file = cacheFile.toOkioPath(), diskCacheKey = safeId),
                mimeType = null,
                dataSource = DataSource.NETWORK
            )
        }

        class Factory(private val appContext: android.content.Context) : Fetcher.Factory<Uri> {
            override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
                return if (data.scheme.equals("fbmedia", ignoreCase = true)) {
                    FbMediaFetcher(appContext, data)
                } else {
                    null
                }
            }
        }
    }
}
