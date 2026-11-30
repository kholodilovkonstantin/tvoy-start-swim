package ru.tvoystart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.tvoystart.monetization.AdPolicy
import ru.tvoystart.monetization.Billing
import ru.tvoystart.monetization.NoBilling

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class MonetizationTest {
    @Test fun adsPolicy() {
        assertTrue(AdPolicy.showAds(adFree = false, isAthlete = false, athleteAge = null))   // тренер
        assertTrue(AdPolicy.showAds(adFree = false, isAthlete = true, athleteAge = 16))
        assertFalse(AdPolicy.showAds(adFree = false, isAthlete = true, athleteAge = 13))     // ребёнок
        assertFalse(AdPolicy.showAds(adFree = true, isAthlete = false, athleteAge = null))   // купил
        assertTrue(AdPolicy.ageRestricted(isAthlete = true, athleteAge = 16))
        assertFalse(AdPolicy.ageRestricted(isAthlete = true, athleteAge = 25))
        assertFalse(AdPolicy.ageRestricted(isAthlete = false, athleteAge = null))
    }

    @Test fun buildWithoutPaySdkFallsBackToNoBilling() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        assertEquals(NoBilling, Billing.create(ctx))
    }
}
