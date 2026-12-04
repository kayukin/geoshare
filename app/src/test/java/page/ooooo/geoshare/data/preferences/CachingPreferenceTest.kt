package page.ooooo.geoshare.data.preferences

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class CachingPreferenceTest {
    @Test
    fun getValue_whenCachingIsMissing_returnsFalse() {
        assertFalse(CachingPreference.getValue(preferencesOf()))
    }

    @Test
    fun setValue_whenCachingIsSet_storesValue() {
        val preferences = mutablePreferencesOf()
        CachingPreference.setValue(preferences, true)
        assertTrue(CachingPreference.getValue(preferences))
        CachingPreference.setValue(preferences, false)
        assertFalse(CachingPreference.getValue(preferences))
    }

    @Test
    fun getValue_whenTtlIsMissing_returnsDefault() {
        assertEquals(30.minutes, CachingTtlPreference.getValue(preferencesOf()))
    }

    @Test
    fun setValue_whenTtlIsSet_storesMinutes() {
        val preferences = mutablePreferencesOf()
        CachingTtlPreference.setValue(preferences, 45.minutes)
        assertEquals(45.minutes, CachingTtlPreference.getValue(preferences))
    }

    @Test
    fun deserialize_whenTtlIsOutsideOfRange_clampsValue() {
        assertEquals(1.minutes, CachingTtlPreference.deserialize("0"))
        assertEquals(10080.minutes, CachingTtlPreference.deserialize("10081"))
        assertEquals(30.minutes, CachingTtlPreference.deserialize("foo"))
    }

    @Test
    fun isValid_whenTtlIsOutsideOfRange_returnsFalse() {
        assertFalse(CachingTtlPreference.isValid("0"))
        assertFalse(CachingTtlPreference.isValid("10081"))
        assertFalse(CachingTtlPreference.isValid("foo"))
        assertTrue(CachingTtlPreference.isValid("1"))
        assertTrue(CachingTtlPreference.isValid("10080"))
    }
}
