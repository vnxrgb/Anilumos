package com.anilili.universal

import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.emptyFlow

/**
 * Opt-in development fixture; NOT a production catalog.
 * Big Buck Bunny is CC BY 3.0, https://peach.blender.org/about/
 * Preserve the complete unmodified film and its credits.
 */
class OpenFilmTestSource : UniversalSource {
    override val id = "blender-open-film-test"
    override val reviewedHosts = setOf("download.blender.org", "commondatastorage.googleapis.com")
    override fun supports(request: UniversalRequest) =
        request.title.archiveIdentifier == null && request.title.kind == UniversalKind.MOVIE && request.title.tmdbId == 10378

    override fun streams(request: UniversalRequest): Flow<UniversalStream> =
        if (supports(request)) flowOf(
            UniversalStream(
                uri = URI("https://download.blender.org/demo/movies/BBB/bbb_sunflower_1080p_30fps_normal.mp4"),
                format = UniversalFormat.MP4,
                height = 1080,
                attribution = "© 2008 Blender Foundation / www.bigbuckbunny.org — CC BY 3.0",
                downloadsAllowed = false,
            ),
            UniversalStream(
                uri = URI("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"),
                format = UniversalFormat.MP4,
                attribution = "© 2008 Blender Foundation / www.bigbuckbunny.org — CC BY 3.0",
                downloadsAllowed = false,
            )
        ) else emptyFlow()
}
