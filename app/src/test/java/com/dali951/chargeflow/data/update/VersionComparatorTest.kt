package com.dali951.chargeflow.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun comparesSemanticVersionsWithAndWithoutVPrefix() {
        assertTrue(VersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("v1.10.0", "1.9.0"))
        assertTrue(VersionComparator.isNewer("2.0.0", "1.9.9"))
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("v0.9.9", "1.0.0"))
    }

    @Test
    fun stableBeatsPreRelease() {
        assertTrue(VersionComparator.isNewer("v1.2.0", "1.2.0-rc1"))
        assertFalse(VersionComparator.isNewer("v1.2.0-beta1", "1.2.0"))
    }

    @Test
    fun malformedVersionsReturnNullAndFalse() {
        assertNull(VersionComparator.parse("not-a-version"))
        assertFalse(VersionComparator.isNewer("abc", "1.0.0"))
    }
}
