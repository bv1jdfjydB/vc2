package com.example.data.remote

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class MusicTrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String,
    val previewUrl: String,
    val durationMs: Long,
    val providerName: String
)

enum class MusicCategory(
    val id: String,
    val labelAr: String,
    val defaultQuery: String
) {
    TRENDING("TRENDING", "رائج الآن", "top hits 2025"),
    MAGHREB_RAI("MAGHREB_RAI", "راي ومغاربي", "cheb khaled soolking"),
    ARABIC("ARABIC", "عربي", "arabic pop classics"),
    LOFI_CHILL("LOFI_CHILL", "هادئ و Lo-Fi", "lofi chill beats"),
    HIPHOP("HIPHOP", "راب وهيب هوب", "hip hop rap"),
    BUSINESS_FOCUS("BUSINESS_FOCUS", "تحفيز وأعمال", "acoustic instrumental upbeat")
}

// --- iTunes Search API Models ---

@Keep
data class ITunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ITunesTrackDto> = emptyList()
)

@Keep
data class ITunesTrackDto(
    val trackId: Long = 0L,
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val artworkUrl100: String? = null,
    val previewUrl: String? = null,
    val trackTimeMillis: Long? = null
)

interface ITunesMusicApi {
    @GET("search")
    suspend fun searchTracks(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 25
    ): ITunesSearchResponse
}

// --- Deezer Public API Fallback Models ---

@Keep
data class DeezerTrackResponse(
    val data: List<DeezerTrackDto> = emptyList()
)

@Keep
data class DeezerTrackDto(
    val id: Long = 0L,
    val title: String? = null,
    val duration: Int = 30,
    val preview: String? = null,
    val artist: DeezerArtistDto? = null,
    val album: DeezerAlbumDto? = null
)

@Keep
data class DeezerArtistDto(
    val name: String? = null
)

@Keep
data class DeezerAlbumDto(
    val title: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null
)

interface DeezerPublicApi {
    @GET("chart/0/tracks")
    suspend fun getTrendingTracks(
        @Query("limit") limit: Int = 25
    ): DeezerTrackResponse

    @GET("search/track")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 25
    ): DeezerTrackResponse
}

class MusicProviderRepository {

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val iTunesApi: ITunesMusicApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://itunes.apple.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ITunesMusicApi::class.java)
    }

    private val deezerApi: DeezerPublicApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.deezer.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DeezerPublicApi::class.java)
    }

    suspend fun fetchCategoryTracks(category: MusicCategory): Result<List<MusicTrackItem>> {
        return fetchTracks(
            query = category.defaultQuery,
            useDeezerChartFallback = category == MusicCategory.TRENDING
        )
    }

    suspend fun searchTracks(query: String): Result<List<MusicTrackItem>> {
        val clean = query.trim()
        if (clean.isBlank()) {
            return fetchCategoryTracks(MusicCategory.TRENDING)
        }
        return fetchTracks(query = clean, useDeezerChartFallback = false)
    }

    private suspend fun fetchTracks(
        query: String,
        useDeezerChartFallback: Boolean
    ): Result<List<MusicTrackItem>> = withContext(Dispatchers.IO) {
        var primaryError: Exception? = null
        try {
            val response = iTunesApi.searchTracks(term = query, limit = 25)
            val mapped = response.results.mapNotNull { dto ->
                val preview = dto.previewUrl?.trim().orEmpty()
                val title = dto.trackName?.trim().orEmpty()
                if (preview.isBlank() || title.isBlank()) return@mapNotNull null
                MusicTrackItem(
                    id = "itunes_${dto.trackId}",
                    title = title,
                    artist = dto.artistName?.trim().orEmpty().ifBlank { "فنان غير معروف" },
                    album = dto.collectionName?.trim().orEmpty(),
                    artworkUrl = dto.artworkUrl100?.replace("100x100bb", "300x300bb").orEmpty(),
                    previewUrl = preview,
                    durationMs = 30_000L, // Standard 30s stream preview duration
                    providerName = "iTunes Music"
                )
            }
            if (mapped.isNotEmpty()) {
                return@withContext Result.success(mapped)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            primaryError = e
        }

        // Fallback to Deezer Public API
        try {
            val deezerResponse = if (useDeezerChartFallback) {
                deezerApi.getTrendingTracks(limit = 25)
            } else {
                deezerApi.searchTracks(query = query, limit = 25)
            }
            val mapped = deezerResponse.data.mapNotNull { dto ->
                val preview = dto.preview?.trim().orEmpty()
                val title = dto.title?.trim().orEmpty()
                if (preview.isBlank() || title.isBlank()) return@mapNotNull null
                MusicTrackItem(
                    id = "deezer_${dto.id}",
                    title = title,
                    artist = dto.artist?.name?.trim().orEmpty().ifBlank { "فنان غير معروف" },
                    album = dto.album?.title?.trim().orEmpty(),
                    artworkUrl = dto.album?.coverMedium.orEmpty(),
                    previewUrl = preview,
                    durationMs = 30_000L,
                    providerName = "Deezer"
                )
            }
            if (mapped.isNotEmpty()) {
                return@withContext Result.success(mapped)
            }
            if (primaryError != null) {
                return@withContext Result.failure(primaryError!!)
            }
            Result.success(emptyList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(primaryError ?: e)
        }
    }

    companion object {
        val instance: MusicProviderRepository by lazy { MusicProviderRepository() }
    }
}
