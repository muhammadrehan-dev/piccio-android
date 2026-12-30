package com.piccio.app.core.music

import android.content.Context
import android.util.Log
import com.piccio.app.core.network.ApiClient
import com.piccio.app.data.model.PiccioJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

@Serializable
data class FavoriteArtistDto(
    val name: String = "",
    @SerialName("artwork_url") val artworkUrl: String? = null,
)

@Serializable
data class MusicProfileDto(
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = false,
    @SerialName("favorite_genres") val favoriteGenres: List<String> = emptyList(),
    @SerialName("favorite_languages") val favoriteLanguages: List<String> = emptyList(),
    @SerialName("favorite_artists") val favoriteArtists: List<FavoriteArtistDto> = emptyList(),
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class MusicHistoryItemDto(
    val id: String = "",
    @SerialName("track_id") val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("listened_ms") val listenedMs: Long = 0L,
    val completed: Boolean = false,
    val skipped: Boolean = false,
    val source: String = "music_tab",
    @SerialName("played_at") val playedAt: String? = null,
) {
    fun toJamTrack(): JamTrack = JamTrack(
        trackId = trackId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
    )
}

@Serializable
data class MusicHistoryResponse(
    val items: List<MusicHistoryItemDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class MusicLikesResponse(
    val items: List<JamTrack> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class MusicOfflineIndexResponse(
    val items: List<JamTrack> = emptyList(),
)

@Serializable
data class TopArtistDto(
    val name: String = "",
    @SerialName("artwork_url") val artworkUrl: String? = null,
    val score: Double = 0.0,
)

@Serializable
data class QuickPickSeedDto(
    val query: String = "",
    val reason: String = "",
    val weight: Double = 0.0,
)

@Serializable
data class DailyMixDto(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    @SerialName("seed_queries") val seedQueries: List<String> = emptyList(),
)

@Serializable
data class BecauseYouListenedDto(
    @SerialName("anchor_artist") val anchorArtist: String = "",
    @SerialName("anchor_track") val anchorTrack: String = "",
    @SerialName("seed_query") val seedQuery: String = "",
)

@Serializable
data class MusicStatsDto(
    @SerialName("liked_count") val likedCount: Int = 0,
    @SerialName("history_count") val historyCount: Int = 0,
    @SerialName("offline_saved_count") val offlineSavedCount: Int = 0,
)

@Serializable
data class MusicFeedResponse(
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = false,
    @SerialName("top_artists") val topArtists: List<TopArtistDto> = emptyList(),
    @SerialName("listen_again") val listenAgain: List<JamTrack> = emptyList(),
    @SerialName("quick_picks_seeds") val quickPicksSeeds: List<QuickPickSeedDto> = emptyList(),
    @SerialName("daily_mixes") val dailyMixes: List<DailyMixDto> = emptyList(),
    @SerialName("because_you_listened_to") val becauseYouListenedTo: BecauseYouListenedDto? = null,
    @SerialName("collaborative_picks") val collaborativePicks: List<JamTrack> = emptyList(),
    val stats: MusicStatsDto = MusicStatsDto(),
)

@Serializable
data class LocalDownloadedTrack(
    val track: JamTrack,
    val filePath: String,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
)

/**
 * Syncs Spotify-style music taste profile, personalized feed, liked songs, listening history,
 * and cloud offline bookmarks with `/api/v1/music/...` while storing actual downloaded audio
 * files strictly on-device for zero-internet playback.
 */
class MusicRepository(
    private val context: Context,
    private val api: ApiClient,
    private val musicService: InnerTubeMusicService,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_MUSIC_SYNC, Context.MODE_PRIVATE)
    private val offlineDir: File by lazy {
        File(context.applicationContext.filesDir, "offline_music").apply { mkdirs() }
    }

    private val _profile = MutableStateFlow<MusicProfileDto?>(null)
    val profile: StateFlow<MusicProfileDto?> = _profile.asStateFlow()

    private val _profileLoaded = MutableStateFlow(false)
    val profileLoaded: StateFlow<Boolean> = _profileLoaded.asStateFlow()

    private val _feed = MutableStateFlow<MusicFeedResponse?>(null)
    val feed: StateFlow<MusicFeedResponse?> = _feed.asStateFlow()

    private val _likedTracks = MutableStateFlow<List<JamTrack>>(emptyList())
    val likedTracks: StateFlow<List<JamTrack>> = _likedTracks.asStateFlow()

    private val _history = MutableStateFlow<List<MusicHistoryItemDto>>(emptyList())
    val history: StateFlow<List<MusicHistoryItemDto>> = _history.asStateFlow()

    private val _historyTotal = MutableStateFlow(0)
    val historyTotal: StateFlow<Int> = _historyTotal.asStateFlow()

    private val _cloudOfflineBookmarks = MutableStateFlow<List<JamTrack>>(emptyList())
    val cloudOfflineBookmarks: StateFlow<List<JamTrack>> = _cloudOfflineBookmarks.asStateFlow()

    private val _downloadedTracks = MutableStateFlow<List<LocalDownloadedTrack>>(loadLocalDownloads())
    val downloadedTracks: StateFlow<List<LocalDownloadedTrack>> = _downloadedTracks.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun syncAllAsync() {
        scope.launch { syncAll() }
    }

    suspend fun syncAll() {
        if (_isSyncing.value) return
        _isSyncing.value = true
        try {
            runCatching { refreshProfile() }
            runCatching { refreshFeed() }
            runCatching { refreshLikes() }
            runCatching { refreshHistory() }
            runCatching { refreshOfflineBookmarks() }
            pruneMissingLocalDownloads()
        } finally {
            _isSyncing.value = false
        }
    }

    fun clearMemoryState() {
        _profile.value = null
        _profileLoaded.value = false
        _feed.value = null
        _likedTracks.value = emptyList()
        _history.value = emptyList()
        _historyTotal.value = 0
        _cloudOfflineBookmarks.value = emptyList()
        _downloadProgress.value = emptyMap()
    }

    // -------------------------------------------------------------------------
    // Onboarding & Taste Profile
    // -------------------------------------------------------------------------

    suspend fun refreshProfile(): MusicProfileDto? = withContext(Dispatchers.IO) {
        val raw = api.getString("/music/profile")
        val dto = PiccioJson.decodeFromString(MusicProfileDto.serializer(), raw)
        _profile.value = dto
        _profileLoaded.value = true
        dto
    }

    suspend fun saveProfile(
        genres: List<String>,
        languages: List<String>,
        artists: List<FavoriteArtistDto>,
    ): MusicProfileDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("favorite_genres", buildJsonArray { genres.distinct().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put("favorite_languages", buildJsonArray { languages.distinct().forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put(
                "favorite_artists",
                buildJsonArray {
                    artists.distinctBy { it.name.trim().lowercase() }.forEach { a ->
                        add(
                            buildJsonObject {
                                put("name", a.name.trim())
                                if (!a.artworkUrl.isNullOrBlank()) put("artwork_url", a.artworkUrl)
                            },
                        )
                    }
                },
            )
            put("onboarding_completed", true)
        }.toString()
        val raw = api.putJson("/music/profile", body)
        val dto = PiccioJson.decodeFromString(MusicProfileDto.serializer(), raw)
        _profile.value = dto
        _profileLoaded.value = true
        runCatching { refreshFeed() }
        dto
    }

    // -------------------------------------------------------------------------
    // Personalized Spotify-Style Feed
    // -------------------------------------------------------------------------

    suspend fun refreshFeed(): MusicFeedResponse? = withContext(Dispatchers.IO) {
        val raw = api.getString("/music/feed")
        val dto = PiccioJson.decodeFromString(MusicFeedResponse.serializer(), raw)
        _feed.value = dto
        if (!_profileLoaded.value) {
            _profile.value = (_profile.value ?: MusicProfileDto()).copy(
                onboardingCompleted = dto.onboardingCompleted,
            )
            _profileLoaded.value = true
        }
        dto
    }

    // -------------------------------------------------------------------------
    // Liked Songs (Cloud Synced)
    // -------------------------------------------------------------------------

    suspend fun refreshLikes(limit: Int = 200, offset: Int = 0): List<JamTrack> = withContext(Dispatchers.IO) {
        val raw = api.getString("/music/likes?limit=$limit&offset=$offset")
        val resp = PiccioJson.decodeFromString(MusicLikesResponse.serializer(), raw)
        _likedTracks.value = resp.items
        resp.items
    }

    fun isLiked(trackId: String): Boolean = _likedTracks.value.any { it.trackId == trackId }

    fun toggleLikeAsync(track: JamTrack): Boolean {
        val currentlyLiked = isLiked(track.trackId)
        val nextLiked = !currentlyLiked
        _likedTracks.value = if (nextLiked) {
            listOf(track) + _likedTracks.value.filterNot { it.trackId == track.trackId }
        } else {
            _likedTracks.value.filterNot { it.trackId == track.trackId }
        }
        scope.launch {
            runCatching {
                if (nextLiked) {
                    val body = buildJsonObject {
                        put("track_id", track.trackId)
                        put("title", track.title)
                        put("artist", track.artist)
                        if (!track.artworkUrl.isNullOrBlank()) put("artwork_url", track.artworkUrl)
                        put("duration_ms", track.durationMs)
                    }.toString()
                    api.postJson("/music/likes", body)
                } else {
                    api.delete("/music/likes/${track.trackId}")
                }
            }.onFailure { err ->
                Log.w("PiccioMusicRepo", "Sync like failed for ${track.trackId}: ${err.message}")
            }
        }
        return nextLiked
    }

    // -------------------------------------------------------------------------
    // Listening Events & History (Feeds the Recommendation Algorithm)
    // -------------------------------------------------------------------------

    fun reportPlayEventAsync(
        track: JamTrack,
        listenedMs: Long,
        completed: Boolean,
        skipped: Boolean,
        source: String,
    ) {
        if (track.trackId.isBlank()) return
        scope.launch {
            runCatching {
                val body = buildJsonObject {
                    put("track_id", track.trackId)
                    put("title", track.title)
                    put("artist", track.artist)
                    if (!track.artworkUrl.isNullOrBlank()) put("artwork_url", track.artworkUrl)
                    put("duration_ms", track.durationMs)
                    put("listened_ms", listenedMs.coerceAtLeast(0L))
                    put("completed", completed)
                    put("skipped", skipped)
                    put("source", source)
                }.toString()
                api.postJson("/music/events/play", body)
            }.onSuccess {
                runCatching { refreshHistory(limit = 60) }
            }.onFailure { err ->
                Log.w("PiccioMusicRepo", "reportPlayEvent failed: ${err.message}")
            }
        }
    }

    suspend fun refreshHistory(limit: Int = 80, offset: Int = 0): List<MusicHistoryItemDto> = withContext(Dispatchers.IO) {
        val raw = api.getString("/music/history?limit=$limit&offset=$offset")
        val resp = PiccioJson.decodeFromString(MusicHistoryResponse.serializer(), raw)
        _history.value = resp.items
        _historyTotal.value = resp.total
        resp.items
    }

    suspend fun deleteHistoryItem(id: String) = withContext(Dispatchers.IO) {
        api.delete("/music/history/$id")
        _history.value = _history.value.filterNot { it.id == id }
        _historyTotal.value = (_historyTotal.value - 1).coerceAtLeast(0)
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        api.delete("/music/history")
        _history.value = emptyList()
        _historyTotal.value = 0
        runCatching { refreshFeed() }
    }

    // -------------------------------------------------------------------------
    // Offline Downloads (Local Audio Files + Cloud Metadata Bookmark Sync)
    // -------------------------------------------------------------------------

    suspend fun refreshOfflineBookmarks(): List<JamTrack> = withContext(Dispatchers.IO) {
        val raw = api.getString("/music/offline")
        val resp = PiccioJson.decodeFromString(MusicOfflineIndexResponse.serializer(), raw)
        _cloudOfflineBookmarks.value = resp.items
        resp.items
    }

    fun getOfflineFile(trackId: String): File? {
        val entry = _downloadedTracks.value.firstOrNull { it.track.trackId == trackId } ?: return null
        val f = File(entry.filePath)
        return if (f.exists() && f.length() > 8_192L) f else null
    }

    fun isDownloadedLocally(trackId: String): Boolean = getOfflineFile(trackId) != null

    fun totalOfflineSizeBytes(): Long = _downloadedTracks.value.sumOf { it.sizeBytes }

    suspend fun downloadTrackForOffline(track: JamTrack): Result<File> = withContext(Dispatchers.IO) {
        getOfflineFile(track.trackId)?.let { existing ->
            syncOfflineBookmarkToServer(track)
            return@withContext Result.success(existing)
        }
        if (_downloadProgress.value.containsKey(track.trackId)) {
            return@withContext Result.failure(IllegalStateException("Already downloading"))
        }

        _downloadProgress.value = _downloadProgress.value + (track.trackId to 0.04f)
        try {
            // Invalidate any stale cached URLs so download always gets a fresh VISIONOS / NewPipe URL
            musicService.invalidateStreamCache(track.trackId)
            val allCandidates = musicService.resolveAudioStreams(track.trackId)
            val directCandidates = allCandidates.filterNot {
                it.url.contains("m3u8", ignoreCase = true) || it.url.contains("/hls_", ignoreCase = true)
            }
            val hlsCandidates = allCandidates.filter {
                it.url.contains("m3u8", ignoreCase = true) || it.url.contains("/hls_", ignoreCase = true)
            }

            val safeId = track.trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val finalFile = File(offlineDir, "$safeId.m4a")
            val tmpFile = File(offlineDir, "$safeId.tmp")

            var lastError: Throwable? = null
            var downloadedOk = false

            // 1. Primary: Chunked byte-range download (prevents YouTube full-GET 403 & throttling!)
            for (cand in directCandidates.take(4)) {
                runCatching {
                    downloadDirectChunked(
                        trackId = track.trackId,
                        cand = cand,
                        tmpFile = tmpFile,
                    )
                    if (finalFile.exists()) finalFile.delete()
                    if (!tmpFile.renameTo(finalFile)) {
                        tmpFile.copyTo(finalFile, overwrite = true)
                        tmpFile.delete()
                    }
                    downloadedOk = true
                }.onFailure { err ->
                    lastError = err
                    runCatching { tmpFile.delete() }
                }
                if (downloadedOk) break
            }

            // 2. Fallback: Download HLS audio segments into a single local playable stream if needed
            if (!downloadedOk && hlsCandidates.isNotEmpty()) {
                for (hls in hlsCandidates.take(2)) {
                    runCatching {
                        downloadHlsAudio(
                            trackId = track.trackId,
                            cand = hls,
                            tmpFile = tmpFile,
                        )
                        if (finalFile.exists()) finalFile.delete()
                        if (!tmpFile.renameTo(finalFile)) {
                            tmpFile.copyTo(finalFile, overwrite = true)
                            tmpFile.delete()
                        }
                        downloadedOk = true
                    }.onFailure { err ->
                        lastError = err
                        runCatching { tmpFile.delete() }
                    }
                    if (downloadedOk) break
                }
            }

            if (!downloadedOk) {
                throw lastError ?: IllegalStateException("Download failed")
            }

            val entry = LocalDownloadedTrack(
                track = track,
                filePath = finalFile.absolutePath,
                sizeBytes = finalFile.length(),
                downloadedAtMs = System.currentTimeMillis(),
            )
            val updated = listOf(entry) + _downloadedTracks.value.filterNot { it.track.trackId == track.trackId }
            _downloadedTracks.value = updated
            saveLocalDownloads(updated)
            syncOfflineBookmarkToServer(track)
            Result.success(finalFile)
        } catch (e: Exception) {
            Log.e("PiccioMusicRepo", "Offline download failed for ${track.trackId}: ${e.message}", e)
            Result.failure(e)
        } finally {
            _downloadProgress.value = _downloadProgress.value - track.trackId
        }
    }

    /**
     * Downloads a YouTube audio stream in 512 KB byte-range chunks using `&range=` query parameter
     * (without sending a conflicting HTTP `Range:` header), matching SimpMusic & YouTube CDN expectations
     * so googlevideo.com returns HTTP 200 cleanly on every chunk.
     */
    private fun downloadDirectChunked(
        trackId: String,
        cand: ResolvedAudioStream,
        tmpFile: File,
    ) {
        val chunkSize = 512 * 1024L
        var offset = 0L
        var totalSize = cand.contentLength.takeIf { it > 0L }
            ?: Regex("[?&]clen=(\\d+)").find(cand.url)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: -1L
        var lastEmit = 0L

        FileOutputStream(tmpFile).use { out ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val end = if (totalSize > 0L) minOf(offset + chunkSize - 1L, totalSize - 1L) else offset + chunkSize - 1L
                val rangedUrl = if (cand.url.contains("range=")) {
                    cand.url.replace(Regex("([?&])range=[^&]*"), "$1range=$offset-$end")
                } else {
                    val sep = if (cand.url.contains("?")) "&" else "?"
                    "${cand.url}${sep}range=$offset-$end"
                }
                val req = Request.Builder()
                    .url(rangedUrl)
                    .header("User-Agent", cand.userAgent)
                    .get()
                    .build()

                var chunkBytes = 0L
                musicService.sharedOkHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}")
                    }
                    if (totalSize <= 0L) {
                        resp.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.let {
                            if (it > 0L) totalSize = it
                        }
                    }
                    resp.body.byteStream().use { input ->
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            chunkBytes += r
                        }
                    }
                }

                offset += chunkBytes
                val now = System.currentTimeMillis()
                if (now - lastEmit > 140L) {
                    lastEmit = now
                    val frac = if (totalSize > 0L) {
                        (offset.toFloat() / totalSize.toFloat()).coerceIn(0.05f, 0.98f)
                    } else {
                        0.5f
                    }
                    _downloadProgress.value = _downloadProgress.value + (trackId to frac)
                }

                if (chunkBytes == 0L) break
                if (totalSize > 0L && offset >= totalSize) break
                if (totalSize <= 0L && chunkBytes < chunkSize) break
            }
            out.flush()
        }

        if (offset < 16_384L) error("Downloaded stream too small ($offset bytes)")
    }

    /**
     * Fallback HLS downloader: parses variant/media m3u8 playlist and saves audio segments locally.
     */
    private fun downloadHlsAudio(
        trackId: String,
        cand: ResolvedAudioStream,
        tmpFile: File,
    ) {
        val masterText = musicService.sharedOkHttpClient.newCall(
            Request.Builder().url(cand.url).header("User-Agent", cand.userAgent).get().build(),
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("HLS master HTTP ${resp.code}")
            resp.body.string()
        }

        val mediaPlaylistUrl = masterText.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("http") && (it.contains("audio", ignoreCase = true) || it.contains("m3u8")) }
            ?: masterText.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
            ?: cand.url

        val playlistText = if (mediaPlaylistUrl == cand.url) {
            masterText
        } else {
            musicService.sharedOkHttpClient.newCall(
                Request.Builder().url(mediaPlaylistUrl).header("User-Agent", cand.userAgent).get().build(),
            ).execute().use { resp ->
                if (!resp.isSuccessful) error("HLS playlist HTTP ${resp.code}")
                resp.body.string()
            }
        }

        val segments = playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.startsWith("http") }
            .toList()
        if (segments.isEmpty()) error("No HLS segments found")

        var totalCopied = 0L
        FileOutputStream(tmpFile).use { out ->
            val buf = ByteArray(16 * 1024)
            segments.forEachIndexed { idx, segUrl ->
                musicService.sharedOkHttpClient.newCall(
                    Request.Builder().url(segUrl).header("User-Agent", cand.userAgent).get().build(),
                ).execute().use { resp ->
                    if (!resp.isSuccessful) error("HLS segment HTTP ${resp.code}")
                    resp.body.byteStream().use { input ->
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            totalCopied += r
                        }
                    }
                }
                val frac = ((idx + 1).toFloat() / segments.size.toFloat()).coerceIn(0.05f, 0.98f)
                _downloadProgress.value = _downloadProgress.value + (trackId to frac)
            }
            out.flush()
        }
        if (totalCopied < 16_384L) error("HLS download too small")
    }

    private suspend fun syncOfflineBookmarkToServer(track: JamTrack) {
        runCatching {
            val body = buildJsonObject {
                put("track_id", track.trackId)
                put("title", track.title)
                put("artist", track.artist)
                if (!track.artworkUrl.isNullOrBlank()) put("artwork_url", track.artworkUrl)
                put("duration_ms", track.durationMs)
            }.toString()
            api.postJson("/music/offline", body)
            if (_cloudOfflineBookmarks.value.none { it.trackId == track.trackId }) {
                _cloudOfflineBookmarks.value = listOf(track) + _cloudOfflineBookmarks.value
            }
        }.onFailure { err ->
            Log.w("PiccioMusicRepo", "Sync offline bookmark failed for ${track.trackId}: ${err.message}")
        }
    }

    suspend fun removeOfflineDownload(trackId: String, removeFromCloud: Boolean = true) = withContext(Dispatchers.IO) {
        val entry = _downloadedTracks.value.firstOrNull { it.track.trackId == trackId }
        if (entry != null) {
            runCatching { File(entry.filePath).delete() }
        }
        val updated = _downloadedTracks.value.filterNot { it.track.trackId == trackId }
        _downloadedTracks.value = updated
        saveLocalDownloads(updated)
        if (removeFromCloud) {
            runCatching { api.delete("/music/offline/$trackId") }
            _cloudOfflineBookmarks.value = _cloudOfflineBookmarks.value.filterNot { it.trackId == trackId }
        }
    }

    suspend fun clearAllLocalDownloads(clearCloudIndex: Boolean = false) = withContext(Dispatchers.IO) {
        _downloadedTracks.value.forEach { entry ->
            runCatching { File(entry.filePath).delete() }
        }
        if (clearCloudIndex) {
            _cloudOfflineBookmarks.value.forEach { t ->
                runCatching { api.delete("/music/offline/${t.trackId}") }
            }
            _cloudOfflineBookmarks.value = emptyList()
        }
        _downloadedTracks.value = emptyList()
        saveLocalDownloads(emptyList())
    }

    private fun pruneMissingLocalDownloads() {
        val existing = _downloadedTracks.value.filter { File(it.filePath).exists() && File(it.filePath).length() > 8_192L }
        if (existing.size != _downloadedTracks.value.size) {
            _downloadedTracks.value = existing
            saveLocalDownloads(existing)
        }
    }

    private fun loadLocalDownloads(): List<LocalDownloadedTrack> {
        val raw = prefs.getString(KEY_LOCAL_DOWNLOADS, null) ?: return emptyList()
        return runCatching {
            PiccioJson.decodeFromString(ListSerializer(LocalDownloadedTrack.serializer()), raw)
                .filter { File(it.filePath).exists() && File(it.filePath).length() > 8_192L }
        }.getOrDefault(emptyList())
    }

    private fun saveLocalDownloads(list: List<LocalDownloadedTrack>) {
        val raw = runCatching {
            PiccioJson.encodeToString(ListSerializer(LocalDownloadedTrack.serializer()), list)
        }.getOrNull() ?: return
        prefs.edit().putString(KEY_LOCAL_DOWNLOADS, raw).apply()
    }

    companion object {
        private const val PREFS_MUSIC_SYNC = "piccio_music_sync_prefs"
        private const val KEY_LOCAL_DOWNLOADS = "local_downloads_json"
    }
}
