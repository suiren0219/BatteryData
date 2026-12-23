package com.smalljelly.batterydata.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPowerUsageReaderTest {
    @Test fun resolvesHomeOnceAndLabelsOnlyVisibleApps() {
        val times = linkedMapOf("android" to 40L, "home" to 30L, "b" to 12L, "a" to 12L, "c" to 6L)
        var lookups = 0
        val labels = mutableListOf<String>()
        val result = rankAppUsage(times, 2, { lookups++; "home" }) { pkg ->
            labels += pkg
            pkg.uppercase()
        }
        assertEquals(1, lookups)
        assertEquals(listOf("b", "a"), labels)
        assertEquals(listOf(AppPowerUsage("b", "B", 12L, 0.12f), AppPowerUsage("a", "A", 12L, 0.12f)), result)
    }

    @Test fun missingOrInaccessibleHomeKeepsNonFrameworkApps() {
        val times = linkedMapOf("android" to 5L, "app" to 1L, "home" to 4L)
        val expected = listOf("home", "app")
        assertEquals(expected, rankAppUsage(times, 6, { null }) { it }.map { it.packageName })
        assertEquals(expected, rankAppUsage(times, 6, { throw SecurityException() }) { it }.map { it.packageName })
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeLimitStillFailsForNonEmptyInput() {
        rankAppUsage(mapOf("app" to 10L), -1, { null }) { it }
    }

    @Test fun noCandidatesAvoidPackageLookups() {
        var lookups = 0
        for (times in listOf(emptyMap(), mapOf("android" to 1L), mapOf("app" to 1L))) {
            val limit = if ("app" in times) 0 else 6
            assertTrue(rankAppUsage(times, limit, { lookups++; null }) { error("unexpected label") }.isEmpty())
        }
        assertEquals(0, lookups)
    }
}
