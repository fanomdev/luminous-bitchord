package com.luminous.app.playback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.AudioStream
import java.util.concurrent.TimeUnit

/**
 * Resolves a YouTube Music video id to a playable audio URL on the device.
 * Stream URLs are bound to the requesting IP, so this must run on-device —
 * a server-side resolver would hand back a URL the phone cannot use.
 */
object StreamResolver {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloader = object : Downloader() {
        override fun execute(request: NpRequest): Response {
            val builder = Request.Builder().url(request.url())
            request.headers().forEach { (name, values) ->
                values.forEach { value -> builder.addHeader(name, value) }
            }
            if (request.headers().none { it.key.equals("User-Agent", true) }) {
                builder.header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36",
                )
            }
            builder.method(
                request.httpMethod(),
                request.dataToSend()?.toRequestBody() ?: ByteArray(0).toRequestBody(),
            )
            client.newCall(builder.build()).execute().use { response ->
                return Response(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    response.body?.string(),
                    request.url(),
                )
            }
        }
    }

    private val initialised by lazy {
        NewPipe.init(downloader)
        true
    }

    suspend fun resolve(videoId: String): String? = withContext(Dispatchers.IO) {
        try {
            initialised
            val extractor = ServiceList.YouTube.getStreamExtractor(
                "https://www.youtube.com/watch?v=$videoId",
            )
            extractor.fetchPage()
            val streams: List<AudioStream> = extractor.audioStreams
            if (streams.isEmpty()) return@withContext null
            // Prefer a real audio-only m4a/opus stream with a usable bitrate.
            val best = streams
                .filter { it.content?.startsWith("http") == true }
                .maxByOrNull { it.bitrate }
                ?: return@withContext null
            best.content
        } catch (_: Exception) {
            null
        }
    }
}
