package com.chilly.bettermigrane

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CadencePlannerTest {
    private val quest3sRates = listOf(72, 80, 90, 120)

    @Test fun mapsFortyFpsToEightyHzAtIntervalTwo() {
        assertEquals(80 to 2, CadencePlanner.findCadence(40, quest3sRates))
    }

    @Test fun mapsFortyFiveFpsToNinetyHzAtIntervalTwo() {
        assertEquals(90 to 2, CadencePlanner.findCadence(45, quest3sRates))
    }

    @Test fun mapsSixtyFpsToOneHundredTwentyHzAtIntervalTwo() {
        assertEquals(120 to 2, CadencePlanner.findCadence(60, quest3sRates))
    }

    @Test fun mapsTwentyFourFpsToSeventyTwoHzAtIntervalThree() {
        assertEquals(72 to 3, CadencePlanner.findCadence(24, quest3sRates))
    }

    @Test fun rejectsThirtyFiveFpsOnQuestThreeS() {
        assertNull(CadencePlanner.findCadence(35, quest3sRates))
    }

    @Test fun rejectsFifteenFpsOnQuestThreeS() {
        assertNull(CadencePlanner.findCadence(15, quest3sRates))
    }

    @Test fun rejectsOutOfRangeTargets() {
        assertNull(CadencePlanner.findCadence(0, quest3sRates))
        assertNull(CadencePlanner.findCadence(241, quest3sRates))
    }
}
