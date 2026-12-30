package com.piccio.app.core.music

import android.util.Log
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Official NewPipeExtractor v0.27.2 OkHttp Downloader & YouTube audio stream resolver —
 * powered by core library desugaring (`desugar_jdk_libs_nio:2.1.5`) for Android 7+ (API 24+).
 * Automatically handles YouTube signature deciphering, `n`-parameter deobfuscation,
 * M4A/Opus adaptive audio streams, and HLS manifest fallback.
 */
class NewPipeAudioExtractor(
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {
    private val downloader = PiccioNewPipeDownloader(okHttpClient)

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            NewPipe.init(downloader, Localization.DEFAULT)
            initialized = true
        }
    }

    /**
     * Extracts an ordered list of playable audio stream candidates (best M4A -> best Opus -> HLS -> muxed)
     * so ExoPlayer can seamlessly fall back if any single CDN edge returns HTTP 403/410.
     */
    fun extractAudioCandidates(videoId: String): List<ResolvedAudioStream> {
        ensureInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)

        val candidates = mutableListOf<ResolvedAudioStream>()
        val audioStreams = info.audioStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() && it.isUrl }

        // 1. Prefer M4A (AAC) audio streams first for universal Android hardware decoding
        val m4a = audioStreams
            .filter { (it.format?.mimeType ?: "").contains("mp4", ignoreCase = true) }
            .sortedByDescending { it.averageBitrate }
        m4a.forEach { s ->
            candidates.add(ResolvedAudioStream(url = s.content, userAgent = DEFAULT_USER_AGENT))
        }

        // 2. Then Opus / WebM audio streams (highest quality)
        val opus = audioStreams
            .filter { !(it.format?.mimeType ?: "").contains("mp4", ignoreCase = true) }
            .sortedByDescending { it.averageBitrate }
        opus.forEach { s ->
            candidates.add(ResolvedAudioStream(url = s.content, userAgent = DEFAULT_USER_AGENT))
        }

        // 3. HLS manifest fallback (works reliably even when direct googlevideo ranges throttle)
        val hls = info.hlsUrl
        if (!hls.isNullOrBlank()) {
            candidates.add(ResolvedAudioStream(url = hls, userAgent = DEFAULT_USER_AGENT))
        }

        // 4. Muxed progressive streams fallback (e.g. itag 18 mp4)
        info.videoStreams.orEmpty()
            .filter { !it.content.isNullOrBlank() && it.isUrl }
            .sortedBy { it.bitrate }
            .take(2)
            .forEach { v ->
                candidates.add(ResolvedAudioStream(url = v.content, userAgent = DEFAULT_USER_AGENT))
            }

        Log.i("PiccioMusic", "NewPipeExtractor found ${candidates.size} playable audio candidates for $videoId")
        return candidates.distinctBy { it.url }
    }

    private class PiccioNewPipeDownloader(
        private val client: OkHttpClient,
    ) : Downloader() {
        @Throws(IOException::class, ReCaptchaException::class)
        override fun execute(request: Request): Response {
            val method = request.httpMethod()
            val url = request.url()
            val headers = request.headers()
            val data = request.dataToSend()

            val contentType = headers.entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                ?.value?.firstOrNull()
                ?.toMediaTypeOrNull()

            val body = when {
                data != null -> data.toRequestBody(contentType)
                method.equals("POST", true) || method.equals("PUT", true) ->
                    ByteArray(0).toRequestBody(contentType)
                else -> null
            }

            val reqBuilder = okhttp3.Request.Builder()
                .url(url)
                .method(method, body)
                .header("User-Agent", DEFAULT_USER_AGENT)

            for ((name, values) in headers) {
                reqBuilder.removeHeader(name)
                for (v in values) {
                    reqBuilder.addHeader(name, v)
                }
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val respBody = resp.body.string()
                return Response(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    respBody,
                    resp.request.url.toString(),
                )
            }
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

        private val initLock = Any()

        @Volatile
        private var initialized = false
    }
}
