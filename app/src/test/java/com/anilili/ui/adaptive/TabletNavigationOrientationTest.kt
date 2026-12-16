package com.anilili.ui.adaptive

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletNavigationOrientationTest {
    @Test fun tabletPortraitUsesBottomNavigation() {
        assertFalse(AppDeviceProfile(AppFormFactor.TABLET, 800, heightDp = 1280).useNavigationRail)
    }

    @Test fun tabletLandscapeUsesSideNavigation() {
        assertTrue(AppDeviceProfile(AppFormFactor.TABLET, 1280, heightDp = 800).useNavigationRail)
    }

    @Test fun phoneAndTvNavigationStayUnchanged() {
        assertFalse(AppDeviceProfile(AppFormFactor.PHONE, 400, heightDp = 800).useNavigationRail)
        assertTrue(AppDeviceProfile(AppFormFactor.TV, 1280, heightDp = 720).useNavigationRail)
    }
}
