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
        assertTrue(AdPolicy.showAds(adFree = false))                                        // всем, включая детей
        assertFalse(AdPolicy.showAds(adFree = true))                                        // купил
        assertTrue(AdPolicy.ageRestricted(isAthlete = true, athleteAge = 10))               // ребёнок — детский режим
        assertTrue(AdPolicy.ageRestricted(isAthlete = true, athleteAge = 16))
        assertTrue(AdPolicy.ageRestricted(isAthlete = true, athleteAge = null))
        assertFalse(AdPolicy.ageRestricted(isAthlete = true, athleteAge = 25))
        assertFalse(AdPolicy.ageRestricted(isAthlete = false, athleteAge = null))           // тренер
    }

    @Test fun buildWithoutPaySdkFallsBackToNoBilling() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        assertEquals(NoBilling, Billing.create(ctx))
    }
}
