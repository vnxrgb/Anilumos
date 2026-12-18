package com.anilili.universal

import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.URI

/**
 * Build a Media3 source for an explicitly reviewed origin.
 * Do not reuse the provider's credentials or permit off-origin redirects.
 * No UI/player lifecycle changes yet.
 */
@androidx.media3.common.util.UnstableApi
object UniversalPlayback {
    fun mediaSource(stream: UniversalStream, reviewedHosts: Set<String>): MediaSource {
        val hosts = reviewedHosts.map { it.lowercase(java.util.Locale.ROOT) }.toSet()
        require(stream.uri.isReviewedHttps(hosts))
        require(stream.subtitles.all { it.uri.isReviewedHttps(hosts) })
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                if (!URI(request.url.toString()).isReviewedHttps(hosts)) {
                    throw IOException("Media request outside reviewed origin")
                }
                chain.proceed(request)
            }.build()
        val item = MediaItem.Builder().setUri(stream.uri.toASCIIString())
            .setMimeType(when (stream.format) {
                UniversalFormat.MP4 -> MimeTypes.VIDEO_MP4
                UniversalFormat.HLS -> MimeTypes.APPLICATION_M3U8
                UniversalFormat.DASH -> MimeTypes.APPLICATION_MPD
                UniversalFormat.EMBED -> error("Embed pages are not native media sources")
            })
            .setSubtitleConfigurations(stream.subtitles.map {
                MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(it.uri.toASCIIString()))
                    .setLanguage(it.language).setMimeType(it.mimeType).build()
            }).build()
        return DefaultMediaSourceFactory(OkHttpDataSource.Factory(client)).createMediaSource(item)
    }
}
