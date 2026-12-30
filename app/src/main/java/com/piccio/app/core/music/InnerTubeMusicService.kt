package com.piccio.app.core.music

import android.util.Log
import com.piccio.app.data.model.PiccioJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
data class JamTrack(
    @SerialName("track_id") val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
)

data class ResolvedAudioStream(
    val url: String,
    val userAgent: String,
    val contentLength: Long = -1L,
)

/**
 * Zero-server, on-device YouTube Music / InnerTube search & audio stream resolver
 * (SimpMusic-style architecture: Piccio server never touches or stores copyrighted audio).
 */
class InnerTubeMusicService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val newPipeExtractor = NewPipeAudioExtractor(client)
    private val streamCache = ConcurrentHashMap<String, Pair<List<ResolvedAudioStream>, Long>>()
    private val moodCache = ConcurrentHashMap<String, Pair<List<JamTrack>, Long>>()
    private val artistArtCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedVisitorData: Pair<String, Long>? = null

    /**
     * Resolves a real HD circular portrait photo URL for any artist via YouTube Music Artists search.
     * Cached in memory so repeat renders are instant.
     */
    suspend fun resolveArtistArtwork(artistName: String): String? = withContext(Dispatchers.IO) {
        val key = artistName.trim().lowercase()
        if (key.isEmpty()) return@withContext null
        artistArtCache[key]?.let { return@withContext it.ifBlank { null } }

        val found = runCatching { fetchArtistPortraitYtMusic(artistName.trim()) }.getOrNull()
            ?: runCatching {
                searchViaYtMusic(artistName.trim(), 2).firstOrNull()?.artworkUrl
            }.getOrNull()

        val hdUrl = found?.let { upgradeArtistThumbResolution(it) }
        artistArtCache[key] = hdUrl.orEmpty()
        hdUrl
    }

    fun getCachedArtistArtwork(artistName: String): String? =
        artistArtCache[artistName.trim().lowercase()]?.ifBlank { null }

    private fun fetchArtistPortraitYtMusic(artistName: String): String? {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20241120.01.00")
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("query", artistName)
            // Official YouTube Music Artists search filter protobuf param
            put("params", "EgWKAQIgAWoMEAMQBBAJEAoQBRAV")
        }.toString()

        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(body.toRequestBody(JSON_MT))
            .build()

        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body.string()
        }
        val root = PiccioJson.parseToJsonElement(raw) as? JsonObject ?: return null
        return findFirstArtistThumb(root)
    }

    private fun findFirstArtistThumb(node: Any?): String? {
        when (node) {
            is JsonObject -> {
                val item = node["musicResponsiveListItemRenderer"] as? JsonObject
                if (item != null) {
                    val thumbs = item["thumbnail"]?.jsonObject
                        ?.get("musicThumbnailRenderer")?.jsonObject
                        ?.get("thumbnail")?.jsonObject
                        ?.get("thumbnails")?.jsonArray
                    val url = thumbs?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
                    if (!url.isNullOrBlank()) return url
                }
                for ((_, v) in node) {
                    findFirstArtistThumb(v)?.let { return it }
                }
            }

            is JsonArray -> {
                for (el in node) {
                    findFirstArtistThumb(el)?.let { return it }
                }
            }
        }
        return null
    }

    private fun upgradeArtistThumbResolution(url: String): String =
        url.replace(Regex("=w\\d+-h\\d+"), "=w360-h360")

    suspend fun loadMoodTracks(moodKey: String, query: String, limit: Int = 16): List<JamTrack> {
        val now = System.currentTimeMillis()
        moodCache[moodKey]?.let { (cached, ts) ->
            if (cached.isNotEmpty() && now - ts < 15 * 60_000L) return cached
        }
        val fresh = searchSongs(query, limit + 6)
            .filter { it.durationMs == 0L || it.durationMs in 45_000L..660_000L }
            .take(limit)
        if (fresh.isNotEmpty()) {
            moodCache[moodKey] = fresh to now
        }
        return fresh
    }

    suspend fun searchSongs(query: String, limit: Int = 20): List<JamTrack> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        // 1. Primary: YouTube Music InnerTube WEB_REMIX Songs search
        val ytmResults = runCatching { searchViaYtMusic(trimmed, limit) }.getOrDefault(emptyList())
        if (ytmResults.isNotEmpty()) return@withContext ytmResults

        // 2. Fallback: YouTube InnerTube WEB search
        runCatching { searchViaYouTubeWeb(trimmed, limit) }.getOrDefault(emptyList())
    }

    private fun searchViaYtMusic(query: String, limit: Int): List<JamTrack> {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20241120.01.00")
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("query", query)
            // Songs filter protobuf param
            put("params", "EgWKAQIIAWoMEAMQBBAJEAoQBRAV")
        }.toString()

        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(body.toRequestBody(JSON_MT))
            .build()

        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body.string()
        }
        val root = PiccioJson.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
        val tracks = mutableListOf<JamTrack>()
        collectMusicShelfItems(root, tracks, limit)
        return tracks.distinctBy { it.trackId }
    }

    private fun collectMusicShelfItems(node: Any?, out: MutableList<JamTrack>, limit: Int) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JsonObject -> {
                val item = node["musicResponsiveListItemRenderer"] as? JsonObject
                if (item != null) {
                    parseYtMusicItem(item)?.let { out.add(it) }
                    return
                }
                for ((_, v) in node) {
                    collectMusicShelfItems(v, out, limit)
                    if (out.size >= limit) return
                }
            }

            is JsonArray -> {
                for (el in node) {
                    collectMusicShelfItems(el, out, limit)
                    if (out.size >= limit) return
                }
            }
        }
    }

    private fun parseYtMusicItem(renderer: JsonObject): JamTrack? {
        val videoId = renderer["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
            ?: findNestedVideoId(renderer)
            ?: return null
        if (videoId.length < 8) return null

        val flexCols = renderer["flexColumns"]?.jsonArray ?: return null
        val title = flexCols.getOrNull(0)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
            ?.takeIf { it.isNotBlank() } ?: return null

        val metaRuns = flexCols.getOrNull(1)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content?.trim() }
            ?.filter { it.isNotEmpty() && it != "•" && it != "·" && !it.equals("Song", true) }
            ?: emptyList()

        val durationStr = metaRuns.lastOrNull { it.contains(":") && it.all { c -> c.isDigit() || c == ':' } }
        val durationMs = parseDurationMs(durationStr)
        val artist = metaRuns.firstOrNull { it != durationStr && !it.endsWith("plays", true) }
            ?: "Unknown Artist"

        val thumbs = renderer["thumbnail"]?.jsonObject
            ?.get("musicThumbnailRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject
            ?.get("thumbnails")?.jsonArray
        val art = thumbs?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return JamTrack(
            trackId = videoId,
            title = title,
            artist = artist,
            artworkUrl = art,
            durationMs = durationMs,
        )
    }

    private fun findNestedVideoId(obj: JsonObject): String? {
        obj["videoId"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.let { return it }
        for ((_, v) in obj) {
            when (v) {
                is JsonObject -> findNestedVideoId(v)?.let { return it }
                is JsonArray -> {
                    for (el in v) {
                        if (el is JsonObject) findNestedVideoId(el)?.let { return it }
                    }
                }

                else -> Unit
            }
        }
        return null
    }

    private fun searchViaYouTubeWeb(query: String, limit: Int): List<JamTrack> {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20241120.01.00")
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("query", "$query audio")
        }.toString()

        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            .post(body.toRequestBody(JSON_MT))
            .build()

        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body.string()
        }
        val root = PiccioJson.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
        val tracks = mutableListOf<JamTrack>()
        collectVideoRenderers(root, tracks, limit)
        return tracks.distinctBy { it.trackId }
    }

    private fun collectVideoRenderers(node: Any?, out: MutableList<JamTrack>, limit: Int) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JsonObject -> {
                val vr = node["videoRenderer"] as? JsonObject
                if (vr != null) {
                    val vid = vr["videoId"]?.jsonPrimitive?.content
                    val title = vr["title"]?.jsonObject?.get("runs")?.jsonArray
                        ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
                    val artist = vr["ownerText"]?.jsonObject?.get("runs")?.jsonArray
                        ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: "YouTube"
                    val durText = vr["lengthText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.content
                    if (!vid.isNullOrBlank() && !title.isNullOrBlank()) {
                        out.add(
                            JamTrack(
                                trackId = vid,
                                title = title,
                                artist = artist,
                                artworkUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                                durationMs = parseDurationMs(durText),
                            ),
                        )
                    }
                    return
                }
                for ((_, v) in node) {
                    collectVideoRenderers(v, out, limit)
                    if (out.size >= limit) return
                }
            }

            is JsonArray -> {
                for (el in node) {
                    collectVideoRenderers(el, out, limit)
                    if (out.size >= limit) return
                }
            }
        }
    }

    private data class InnerTubePlayerClient(
        val clientName: String,
        val clientIdHeader: String,
        val clientVersion: String,
        val userAgent: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdk: Int? = null,
        val useMusicHost: Boolean = false,
    )

    private fun fetchVisitorDataSync(): String {
        val now = System.currentTimeMillis()
        cachedVisitorData?.let { (v, ts) ->
            if (v.isNotBlank() && now - ts < 30 * 60_000L) return v
        }
        return runCatching {
            val req = Request.Builder()
                .url("https://music.youtube.com/sw.js_data")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                .get()
                .build()
            val raw = client.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else "" }
            val match = Regex("Cg[a-zA-Z0-9%_-]{10,48}").find(raw)?.value.orEmpty()
            if (match.isNotBlank()) {
                cachedVisitorData = match to now
            }
            match
        }.getOrDefault("")
    }

    /**
     * Resolves an ordered list of playable audio streams for ExoPlayer & Offline Downloads:
     * 1. Primary: SimpMusic VISIONOS InnerTube client (direct un-throttled M4A/Opus URLs, zero cipher, HTTP 200/206)
     * 2. Fallback: Official NewPipeExtractor v0.27.2 (JS signature & n-param deobfuscation + HLS)
     * 3. Emergency Fallback: Direct InnerTube IOS / ANDROID_VR clients
     */
    suspend fun resolveAudioStreams(videoId: String): List<ResolvedAudioStream> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        streamCache[videoId]?.let { (cached, cachedAt) ->
            if (cached.isNotEmpty() && now - cachedAt < 20 * 60_000L) return@withContext cached
        }

        val collected = mutableListOf<ResolvedAudioStream>()

        // 1. Primary: SimpMusic VISIONOS client (fast ~200ms JSON, direct M4A/Opus with zero 403)
        runCatching {
            val visionStreams = fetchVisionOsStreams(videoId)
            collected.addAll(visionStreams)
            if (visionStreams.isNotEmpty()) {
                Log.i("PiccioMusic", "VISIONOS resolved ${visionStreams.size} direct audio streams for $videoId")
            }
        }.onFailure { err ->
            Log.w("PiccioMusic", "VISIONOS failed for $videoId: ${err.message}")
        }

        // 2. Fallback: Official NewPipeExtractor v0.27.2 (handles age/region edge cases + HLS manifest)
        if (collected.isEmpty()) {
            runCatching {
                collected.addAll(newPipeExtractor.extractAudioCandidates(videoId))
            }.onFailure { err ->
                Log.w("PiccioMusic", "NewPipeExtractor failed for $videoId: ${err.message}")
            }
        }

        // 3. Emergency Fallback: Direct InnerTube clients
        if (collected.isEmpty()) {
            val visitorData = fetchVisitorDataSync()
            val clients = listOf(
                InnerTubePlayerClient(
                    clientName = "IOS",
                    clientIdHeader = "5",
                    clientVersion = "20.10.4",
                    userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                    deviceMake = "Apple",
                    deviceModel = "iPhone16,2",
                    osName = "iPhone",
                    osVersion = "18.3.2.22D82",
                ),
                InnerTubePlayerClient(
                    clientName = "ANDROID_VR",
                    clientIdHeader = "28",
                    clientVersion = "1.65.10",
                    userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                    deviceMake = "Oculus",
                    deviceModel = "Quest 3",
                    osName = "Android",
                    osVersion = "12L",
                    androidSdk = 32,
                ),
            )
            for (cfg in clients) {
                runCatching {
                    fetchStreamWithClient(videoId, cfg, visitorData)?.let { url ->
                        collected.add(ResolvedAudioStream(url = url, userAgent = cfg.userAgent))
                    }
                }
            }
        }

        val unique = collected.distinctBy { it.url }
        if (unique.isEmpty()) {
            error("Could not resolve playable audio stream for track $videoId")
        }
        streamCache[videoId] = unique to now
        unique
    }

    private fun fetchVisionOsVisitorId(): String {
        val ua = VISION_OS_UA
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "VISIONOS")
                    put("clientVersion", "1.02")
                    put("clientScreen", "WATCH")
                    put("platform", "MOBILE")
                    put("deviceMake", "Apple")
                    put("deviceModel", "RealityDevice14,1")
                    put("osName", "visionOS")
                    put("osVersion", "25.6.0.23O471")
                    put("hl", "en")
                    put("gl", "GB")
                    put("utcOffsetMinutes", 0)
                }
            }
        }.toString()

        val req = Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false")
            .header("User-Agent", ua)
            .header("X-YouTube-Client-Name", "101")
            .header("X-YouTube-Client-Version", "1.02")
            .header("Accept-Language", "en-GB, en;q=0.9")
            .post(body.toRequestBody(JSON_MT))
            .build()

        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ""
            resp.body.string()
        }
        val root = PiccioJson.parseToJsonElement(raw) as? JsonObject ?: return ""
        return root["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.content.orEmpty()
    }

    private fun fetchVisionOsStreams(videoId: String): List<ResolvedAudioStream> {
        val ua = VISION_OS_UA
        val visitorData = runCatching { fetchVisionOsVisitorId() }.getOrDefault("")
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "VISIONOS")
                    put("clientVersion", "1.02")
                    put("clientScreen", "WATCH")
                    put("platform", "MOBILE")
                    if (visitorData.isNotBlank()) put("visitorData", visitorData)
                    put("deviceMake", "Apple")
                    put("deviceModel", "RealityDevice14,1")
                    put("osName", "visionOS")
                    put("osVersion", "25.6.0.23O471")
                    put("hl", "en")
                    put("gl", "GB")
                    put("utcOffsetMinutes", 0)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()

        val reqBuilder = Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&id=$videoId")
            .header("User-Agent", ua)
            .header("X-YouTube-Client-Name", "101")
            .header("X-YouTube-Client-Version", "1.02")
            .header("Accept-Language", "en")
            .post(body.toRequestBody(JSON_MT))
        if (visitorData.isNotBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }

        val raw = client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body.string()
        }
        val root = PiccioJson.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
        val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.content
        if (status != null && status != "OK") {
            Log.w("PiccioMusic", "VISIONOS playability=$status for $videoId")
            return emptyList()
        }
        val streamingData = root["streamingData"] as? JsonObject ?: return emptyList()
        val adaptive = streamingData["adaptiveFormats"] as? JsonArray ?: JsonArray(emptyList())
        val formats = streamingData["formats"] as? JsonArray ?: JsonArray(emptyList())

        val out = mutableListOf<ResolvedAudioStream>()

        // Prefer high-bitrate AAC (audio/mp4 itag 140/139) first for universal Android hardware decoding + clean .m4a downloads
        adaptive.mapNotNull { it as? JsonObject }
            .filter { obj ->
                val mime = obj["mimeType"]?.jsonPrimitive?.content.orEmpty()
                val directUrl = obj["url"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                mime.startsWith("audio/") && !directUrl.isNullOrBlank()
            }
            .sortedByDescending { obj ->
                val mime = obj["mimeType"]?.jsonPrimitive?.content.orEmpty()
                val bitrate = obj["bitrate"]?.jsonPrimitive?.longOrNull ?: 0L
                val bonus = if (mime.contains("audio/mp4")) 300_000L else 0L
                bitrate + bonus
            }
            .forEach { obj ->
                val url = obj["url"]?.jsonPrimitive?.content ?: return@forEach
                val clen = obj["contentLength"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.toLongOrNull() ?: -1L
                out.add(ResolvedAudioStream(url = url, userAgent = ua, contentLength = clen))
            }

        // HLS manifest fallback if provided
        streamingData["hlsManifestUrl"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.let { hls ->
            if (hls.isNotBlank()) out.add(ResolvedAudioStream(url = hls, userAgent = ua))
        }

        // Muxed progressive fallback
        formats.mapNotNull { it as? JsonObject }.forEach { obj ->
            val url = obj["url"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return@forEach
            val clen = obj["contentLength"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.toLongOrNull() ?: -1L
            out.add(ResolvedAudioStream(url = url, userAgent = ua, contentLength = clen))
        }

        return out.distinctBy { it.url }
    }

    fun invalidateStreamCache(videoId: String) {
        streamCache.remove(videoId)
    }

    val sharedOkHttpClient: OkHttpClient get() = client

    private fun fetchStreamWithClient(
        videoId: String,
        cfg: InnerTubePlayerClient,
        visitorData: String,
    ): String? {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", cfg.clientName)
                    put("clientVersion", cfg.clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    cfg.deviceMake?.let { put("deviceMake", it) }
                    cfg.deviceModel?.let { put("deviceModel", it) }
                    cfg.osName?.let { put("osName", it) }
                    cfg.osVersion?.let { put("osVersion", it) }
                    cfg.androidSdk?.let { put("androidSdkVersion", it) }
                    if (visitorData.isNotBlank()) put("visitorData", visitorData)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()

        val endpoint = if (cfg.useMusicHost) {
            "https://music.youtube.com/youtubei/v1/player?prettyPrint=false"
        } else {
            "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        }

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("User-Agent", cfg.userAgent)
            .header("X-YouTube-Client-Name", cfg.clientIdHeader)
            .header("X-YouTube-Client-Version", cfg.clientVersion)
            .post(body.toRequestBody(JSON_MT))
        if (visitorData.isNotBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }

        val raw = client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body.string()
        }

        val root = PiccioJson.parseToJsonElement(raw) as? JsonObject ?: return null
        val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.content
        if (status != null && status != "OK") {
            Log.w("PiccioMusic", "${cfg.clientName} playability=$status for $videoId")
            return null
        }
        val streamingData = root["streamingData"] as? JsonObject ?: return null
        val adaptive = streamingData["adaptiveFormats"] as? JsonArray ?: JsonArray(emptyList())
        val formats = streamingData["formats"] as? JsonArray ?: JsonArray(emptyList())

        // Prefer high-bitrate AAC (audio/mp4 itag 140/139) then Opus for universal ExoPlayer compatibility
        val bestAudio = adaptive
            .mapNotNull { it as? JsonObject }
            .filter { obj ->
                val mime = obj["mimeType"]?.jsonPrimitive?.content.orEmpty()
                val directUrl = obj["url"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                mime.startsWith("audio/") && !directUrl.isNullOrBlank()
            }
            .sortedByDescending { obj ->
                val mime = obj["mimeType"]?.jsonPrimitive?.content.orEmpty()
                val bitrate = obj["bitrate"]?.jsonPrimitive?.longOrNull ?: 0L
                val bonus = if (mime.contains("audio/mp4")) 200_000L else 0L
                bitrate + bonus
            }
            .firstOrNull()
            ?.get("url")?.jsonPrimitive?.content

        if (!bestAudio.isNullOrBlank()) return bestAudio

        return formats
            .mapNotNull { it as? JsonObject }
            .firstNotNullOfOrNull { it["url"]?.takeIf { u -> u !is JsonNull }?.jsonPrimitive?.content }
    }

    private fun parseDurationMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    companion object {
        private val JSON_MT = "application/json; charset=utf-8".toMediaType()
        const val VISION_OS_UA =
            "com.google.visionos.youtube/1.02(RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X; )"
    }
}
