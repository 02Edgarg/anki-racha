package dev.ankiracha.ui

import androidx.core.content.UnusedAppRestrictionsConstants as C
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnusedAppRestrictionsTest {

    @Test fun avisaSoloSiLaRestriccionEstaActiva() {
        assertTrue(UnusedAppRestrictions.isRestricted(C.API_30_BACKPORT))
        assertTrue(UnusedAppRestrictions.isRestricted(C.API_30))
        assertTrue(UnusedAppRestrictions.isRestricted(C.API_31))
        assertFalse(UnusedAppRestrictions.isRestricted(C.DISABLED))
        assertFalse(UnusedAppRestrictions.isRestricted(C.FEATURE_NOT_AVAILABLE))
        assertFalse(UnusedAppRestrictions.isRestricted(C.ERROR))
    }
}
