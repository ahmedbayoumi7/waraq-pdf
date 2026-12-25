package app.waraq.pdf

import app.waraq.pdf.data.LayoutMode
import app.waraq.pdf.data.parseLayoutMode
import app.waraq.pdf.data.resolveIsTablet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutModeResolverTest {

    @Test
    fun autoModeUsesMobileBelow600Dp() {
        assertFalse(resolveIsTablet(LayoutMode.AUTO, widthDp = 390))
    }

    @Test
    fun autoModeUsesTabletAtOrAbove600Dp() {
        assertTrue(resolveIsTablet(LayoutMode.AUTO, widthDp = 720))
    }

    @Test
    fun mobileModeOverridesWideScreen() {
        assertFalse(resolveIsTablet(LayoutMode.MOBILE, widthDp = 900))
    }

    @Test
    fun tabletModeOverridesNarrowScreen() {
        assertTrue(resolveIsTablet(LayoutMode.TABLET, widthDp = 360))
    }

    @Test
    fun parseLayoutModeHandlesValidAndInvalidValues() {
        assertEquals(LayoutMode.TABLET, parseLayoutMode("TABLET"))
        assertEquals(LayoutMode.MOBILE, parseLayoutMode("MOBILE"))
        assertEquals(LayoutMode.AUTO, parseLayoutMode("INVALID"))
        assertEquals(LayoutMode.AUTO, parseLayoutMode(null))
    }
}
