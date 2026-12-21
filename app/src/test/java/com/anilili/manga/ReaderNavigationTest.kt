package com.anilili.manga

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderNavigationTest {
    @Test fun bookBendStartsAndEndsFlatAndVariesAcrossSheet() {
        assertEquals(0f, readerBookBendAngle(0f, 0f, 0f), .001f)
        assertEquals(0f, readerBookBendAngle(0f, 1f, 1f), .001f)
        assertEquals(kotlin.math.PI.toFloat(), readerBookBendAngle(1f, 0f, 0f), .001f)
        assertEquals(kotlin.math.PI.toFloat(), readerBookBendAngle(1f, 1f, 1f), .001f)
        assertEquals(true, readerBookBendAngle(.5f, 0f, .5f) < readerBookBendAngle(.5f, 1f, .5f))
    }

    @Test fun artworkGeometryExcludesLetterboxingAndHonorsScale() {
        val source = androidx.compose.ui.geometry.Size(600f, 900f)
        val viewport = androidx.compose.ui.geometry.Size(1200f, 900f)
        val fit = readerArtworkRect(source, viewport, ReaderScale.FIT)
        assertEquals(300f, fit.left, .001f)
        assertEquals(900f, fit.right, .001f)
        assertEquals(0f, fit.top, .001f)
        assertEquals(900f, fit.bottom, .001f)
        assertEquals(600f, readerArtworkRect(source, viewport, ReaderScale.FIT, 0f).right, .001f)
        assertEquals(600f, readerArtworkRect(source, viewport, ReaderScale.FIT, 1f).left, .001f)
        assertEquals(1200f, readerArtworkRect(source, viewport, ReaderScale.WIDTH).width, .001f)
        assertEquals(900f, readerArtworkRect(source, viewport, ReaderScale.STRETCH).height, .001f)
    }

    @Test fun physicalBookPagesAndDirection() {
        val pair = listOf(4, 5)
        assertEquals(4, readerBookPage(pair, true, false, false, false))
        assertEquals(5, readerBookPage(pair, false, false, false, false))
        assertEquals(5, readerBookPage(pair, true, true, false, false))
        assertEquals(4, readerBookPage(pair, false, true, false, false))
        assertEquals(null, readerBookPage(listOf(0), true, false, false, true))
        assertEquals(0, readerBookPage(listOf(0), false, false, false, true))
        assertEquals(0, readerBookPage(listOf(0), true, true, false, true))
        assertEquals(false, readerBookMovesLeft(1, false))
        assertEquals(true, readerBookMovesLeft(1, true))
        assertEquals(true, readerBookMovesLeft(-1, false))
    }

    @Test fun bookModeUsesRealHingeAndAdaptsToNarrowWindows() {
        val panes = readerBookPanes(1000f, 430f, 470f, 10f, 8f)
        assertEquals(true, panes.hingeAware)
        assertEquals(40f, panes.gapPx, .001f)
        assertEquals(420f / 980f, panes.leftWeight, .001f)
        assertEquals(520f / 980f, panes.rightWeight, .001f)
        assertEquals(false, readerBookPanes(1000f, 10f, 20f, 0f, 8f).hingeAware)
        assertEquals(false, readerBookIsSpread(390f, 800f, false))
        assertEquals(true, readerBookIsSpread(700f, 400f, false))
        assertEquals(true, readerBookIsSpread(550f, 700f, true))
    }

    @Test fun curlGeometryKeepsContinuityAcrossPagerMidpointAndCancellation() {
        assertEquals(.49f, readerCurlTravel(3, .49f, 3), .001f)
        assertEquals(.51f, readerCurlTravel(4, -.49f, 3), .001f)
        assertEquals(-.51f, readerCurlTravel(2, .49f, 3), .001f)
        assertEquals(0f, readerCurlTravel(3, 0f, 3), .001f)
        assertEquals(1f, readerCurlGeometry(0f, false).edge, .001f)
        assertEquals(0f, readerCurlGeometry(1f, false).edge, .001f)
        assertEquals(0f, readerCurlGeometry(0f, false).band, .001f)
        assertEquals(0f, readerCurlGeometry(1f, false).band, .001f)
        assertEquals(true, readerCurlGeometry(.5f, true).band < readerCurlGeometry(.5f, false).band)
    }

    @Test fun unzoomedSwipesBelongToPagerAndWebtoonList() {
        assertEquals(false, readerOwnsTransform(1, 1f))
        assertEquals(true, readerOwnsTransform(2, 1f))
        assertEquals(true, readerOwnsTransform(1, 2f))
        assertEquals(false, readerOwnsTransform(1, 1.0001f))
        assertEquals(true, readerOwnsTransform(1, 1f, zoomAnimating = true))
    }

    @Test fun doubleTapZoomTogglesAndReversesInFlight() {
        assertEquals(2f, readerDoubleTapZoomTarget(1f), .001f)
        assertEquals(1f, readerDoubleTapZoomTarget(2f), .001f)
        assertEquals(1f, readerDoubleTapZoomTarget(3.5f), .001f)
        assertEquals(1f, readerDoubleTapZoomTarget(1f, 2f), .001f)
        assertEquals(2f, readerDoubleTapZoomTarget(1.5f, 1f), .001f)
    }

    @Test fun animatedZoomFramesKeepTheTapPointAndRestoreThePage() {
        for (scale in listOf(1.1f, 1.25f, 1.5f, 1.75f, 2f)) {
            val pan = readerZoomAxis(0f, 1f, scale, 75f, 100f, 0f)
            assertEquals(75f, 50f + 25f * scale + pan, .001f)
            val edgePan = readerZoomAxis(0f, 1f, scale, 100f, 100f, 0f)
            assertEquals(-50f * (scale - 1f), edgePan, .001f)
        }
        assertEquals(-12.5f, readerZoomAxis(-25f, 2f, 1.5f, 75f, 100f, 0f), .001f)
        assertEquals(0f, readerZoomAxis(-25f, 2f, 1f, 75f, 100f, 0f), .001f)
    }

    @Test fun zoomKeepsFocusAndClampsPan() {
        assertEquals(-25f, readerZoomAxis(0f, 1f, 2f, 75f, 100f, 0f), .001f)
        assertEquals(50f, readerZoomAxis(0f, 2f, 2f, 50f, 100f, 200f), .001f)
        assertEquals(-50f, readerZoomAxis(0f, 2f, 2f, 50f, 100f, -200f), .001f)
        assertEquals(0f, readerZoomAxis(50f, 2f, 1f, 50f, 100f, 10f), .001f)
        assertEquals(0f, readerZoomAxis(0f, 1f, 2f, 0f, 0f, 10f), .001f)
    }

    @Test fun groupsKeepAllPagesAndOddEnding() {
        assertEquals(listOf(listOf(0,1), listOf(2,3), listOf(4)), readerPageGroups(5, true, false))
        assertEquals(listOf(listOf(0), listOf(1,2), listOf(3,4)), readerPageGroups(5, true, true))
        assertEquals(listOf(listOf(0), listOf(1)), readerPageGroups(2, false, true))
        assertEquals(emptyList<List<Int>>(), readerPageGroups(0, true, true))
    }
    @Test fun tapZonesRespectReadingDirectionAndInversion() {
        assertEquals(1, readerTapDirection(.1f,.5f,ReaderTapZones.SIDES,true,false))
        assertEquals(-1, readerTapDirection(.1f,.5f,ReaderTapZones.SIDES,false,false))
        assertEquals(-1, readerTapDirection(.1f,.5f,ReaderTapZones.SIDES,true,true))
        assertEquals(0, readerTapDirection(.5f,.5f,ReaderTapZones.SIDES,true,false))
        assertEquals(1, readerTapDirection(.5f,.9f,ReaderTapZones.TOP_BOTTOM,false,false))
        assertEquals(0, readerTapDirection(.9f,.9f,ReaderTapZones.OFF,false,false))
    }
}
