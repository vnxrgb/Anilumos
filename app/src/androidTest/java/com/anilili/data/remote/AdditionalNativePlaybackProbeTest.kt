package com.anilili.data.remote

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anilili.data.model.Media
import com.anilili.data.model.MediaTitle
import com.anilili.data.model.StreamItem
import com.anilili.ui.watch.videoMimeType
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt-in real-device probe for a single provider and a title authorized for playback.
 * No fallback. A published embed alone is not a playback pass.
 * Pass probeProvider, probeAnilistId, probeMalId, probeTitle, probeEpisode and
 * optionally probeRomaji, probeAudio. Without explicit inputs this test is skipped.
 */
@RunWith(AndroidJUnit4::class)
class AdditionalNativePlaybackProbeTest {
    @Test
    fun catalogueSourceAndNativePlayback() {
        val args = InstrumentationRegistry.getArguments()
        val name = args.getString("probeProvider").orEmpty()
        val id = args.getString("probeAnilistId")?.toIntOrNull()
        val mal = args.getString("probeMalId")?.toIntOrNull()
        val title = args.getString("probeTitle").orEmpty()
        val episode = args.getString("probeEpisode")?.toIntOrNull()
        assumeTrue("Explicit authorized fixture title required",
            name in setOf("animedunya", "animenosub", "pahenime", "anihq", "animesalt", "mmani", "jkanime", "tioanime", "monoschinos", "animeflv") &&
                id != null && episode != null && episode > 0 && title.isNotBlank())
        val audio = args.getString("probeAudio") ?: "sub"
        require(audio in setOf("sub", "dub"))
        val media = Media(id = requireNotNull(id), idMal = mal,
            title = MediaTitle(english = title, romaji = args.getString("probeRomaji")))
        val provider = AdditionalNativeProviders(OkHttpClient(), Json { ignoreUnknownKeys = true })
        val catalogue = provider.availability(name, media)
        val episodes = if (audio == "dub") catalogue.dub else catalogue.sub
        assertTrue("$name CATALOGUE: episode not listed", requireNotNull(episode) in episodes)
        val resolved = provider.sources(name, media, audio, episode)
        assertTrue("$name RESOLUTION: empty source list", resolved.streams.isNotEmpty())
        println("NativeProbe: $name catalogue=PASS sources=" + resolved.streams.size +
            " subtitles=" + resolved.subtitles.size)
        val direct = resolved.streams.filter { it.type in setOf("hls", "mp4", "dash", "file") }
        assertTrue("$name EMBED_ONLY: native playback not verified; test published player separately", direct.isNotEmpty())
        // Verify one direct source, never another provider.
        val stream = direct.first()
        assertTrue("$name PLAYBACK: Media3 did not reach READY", reachesReady(stream))
        println("NativeProbe: $name nativeBuffering=PASS; subtitle/audio fidelity not verified")
    }

    private fun reachesReady(stream: StreamItem): Boolean {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val complete = CountDownLatch(1)
        var player: ExoPlayer? = null
        var ready = false
        var failed = false
        try {
            instrumentation.runOnMainSync {
                val headers = mutableMapOf<String, String>()
                stream.referer?.let { headers["Referer"] = it }
                val factory = DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers)
                val exo = ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build()
                player = exo
                exo.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            ready = true
                            complete.countDown()
                        }
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        failed = true
                        println("NativeProbe: player error=" + error.errorCodeName)
                        complete.countDown()
                    }
                })
                exo.setMediaItem(MediaItem.Builder().setUri(stream.url)
                    .setMimeType(videoMimeType(stream.type, stream.url)).build())
                exo.prepare()
            }
            return complete.await(45, TimeUnit.SECONDS) && ready && !failed
        } finally {
            instrumentation.runOnMainSync { player?.release() }
        }
    }
}
