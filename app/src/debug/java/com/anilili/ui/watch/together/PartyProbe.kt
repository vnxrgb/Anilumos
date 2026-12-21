package com.anilili.ui.watch.together

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.anilili.ui.adaptive.*
import com.anilili.ui.theme.MiruroTheme
import kotlinx.coroutines.delay

/** Isolated debug activity for the emulator. Plays a local silent test clip. */
class PartyProbe : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val profile = rememberAppDeviceProfile()
            val scope = rememberCoroutineScope()
            val room = remember { WatchPartySession(1, scope, initialDisplayName = "Emulator") }
            val player = remember { ExoPlayer.Builder(this@PartyProbe).build() }
            DisposableEffect(Unit) {
                player.setMediaItem(MediaItem.Builder().setUri("asset:///silence.wav").setMediaId("test").build())
                player.prepare()
                room.bind(player, 1, "1", "test")
                onDispose { room.dispose(); player.release() }
            }
            CompositionLocalProvider(LocalAppDeviceProfile provides profile) {
                MiruroTheme {
                    TvWatchPartyPanel(room, onDismiss = { finish() })
                }
            }
            LaunchedEffect(Unit) {
                check(profile.isTv)
                while (player.duration <= 0) delay(100)
                android.util.Log.i("PartyProbe", "READY")
                repeat(60) {
                    if (room.companionServer == null) {
                        if (it == 36 && !room.isActive) {
                            android.util.Log.i("PartyProbe", "Fallback create")
                            room.create("Emulator")
                        }
                        if (it == 48 && room.companionServer == null) {
                            android.util.Log.i("PartyProbe", "Fallback pairing")
                            check(room.startCompanion())
                        }
                        delay(1000)
                    }
                }
                android.util.Log.i("PartyProbe", "Server ready")
                val server = requireNotNull(room.companionServer)
                delay(1200)
                val phone = TvCompanionClient(requireNotNull(TvCompanionInvite.parse(server.invite.encode())))
                check(phone.send().hosting)
                check(phone.send("play").accepted)
                delay(500)
                check(player.isPlaying)
                check(phone.send("pause").accepted)
                check(!player.playWhenReady)
                check(phone.send("forward").accepted)
                check(player.currentPosition in 10000L..14000L)
                check(!phone.send("floating", "false").floating)
                check(room.ui.memberCount == 1)
                check(!TvCompanionClient(server.invite).send().accepted)
                check(phone.send("disconnect").accepted)
                delay(500)
                check(room.companionServer == null)
                android.util.Log.i("PartyProbe", "PASSED")
            }
        }
    }
}
