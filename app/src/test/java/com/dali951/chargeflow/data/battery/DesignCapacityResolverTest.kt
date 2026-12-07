package com.dali951.chargeflow.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignCapacityResolverTest {

    private val catalog = DeviceCapacityCatalog(
        exact = mapOf("Pixel 8 Pro" to 5050),
        prefixes = mapOf("SM-S918" to 5000, "SM-S9" to 4000),
        dualCellPrefixes = listOf("CPH258", "NE221"),
    )

    @Test
    fun priorityManualOverPowerProfileOverTable() {
        val resolver = DesignCapacityResolver(catalog) { 4855 }
        assertEquals(
            DesignCapacityResult.Known(4650, DesignCapacityResult.Source.MANUAL),
            resolver.resolve(4650, "SM-S918B"),
        )
        assertEquals(
            DesignCapacityResult.Known(4855, DesignCapacityResult.Source.POWER_PROFILE),
            resolver.resolve(null, "SM-S918B"),
        )
    }

    @Test
    fun longestPrefixWinsWhenPowerProfileBlocked() {
        val resolver = DesignCapacityResolver(catalog) { null }
        assertEquals(
            DesignCapacityResult.Known(5000, DesignCapacityResult.Source.DEVICE_TABLE),
            resolver.resolve(null, "SM-S918B"),
        )
        assertEquals(
            DesignCapacityResult.Known(5050, DesignCapacityResult.Source.DEVICE_TABLE),
            resolver.resolve(null, "Pixel 8 Pro"),
        )
    }

    @Test
    fun returnsNeedsManualEntryInsteadOfFakingCapacity() {
        val resolver = DesignCapacityResolver(catalog) { null }
        assertEquals(
            DesignCapacityResult.NeedsManualEntry,
            resolver.resolve(null, "UnknownPhoneX"),
        )
    }

    @Test
    fun dualCellDetectionUsesVoltageAndModelPrefix() {
        val resolver = DesignCapacityResolver(catalog)
        assertTrue(resolver.isLikelyDualCell("Unknown", 7800))
        assertTrue(resolver.isLikelyDualCell("CPH2581", 4200))
        assertFalse(resolver.isLikelyDualCell("SM-S918B", 4200))
    }
}
