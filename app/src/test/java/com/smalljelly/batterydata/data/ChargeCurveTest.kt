package com.smalljelly.batterydata.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeCurveTest {
    private fun ChargeCurve.sample(i: Int) = add(i.toFloat(), i * 5_000L, i + 20f)

    @Test fun compactionKeepsAllThreeColumnsAlignedAcrossMultipleThresholds() {
        val curve = ChargeCurve()
        for (i in 1..17_280) {
            curve.sample(i)
            assertTrue(curve.power.size <= 720)
            assertEquals(curve.power.size, curve.timeOffsets.size)
            assertEquals(curve.power.size, curve.temperatures.size)
            if (i == 720) assertEquals(720, curve.power.size)
            if (i == 721 || i == 1081) assertEquals(361, curve.power.size)
        }
        val watts = curve.power.downsample()
        assertEquals(120, watts.size)
        assertEquals(1f, watts.first())
        assertEquals(17_280f, watts.last())
        assertEquals(watts.map { it.toLong() * 5_000L }, curve.timeOffsets.downsample())
        assertEquals(watts.map { it + 20f }, curve.temperatures.downsample())
    }

    @Test fun restoredCurveContinuesLikeAnUninterruptedRecording() {
        val uninterrupted = ChargeCurve()
        for (i in 1..850) uninterrupted.sample(i)
        val json = JSONObject().put("powerCount", 850)
        uninterrupted.writeTo(json)
        val resumed = ChargeCurve().apply { restore(JSONObject(json.toString())) }
        for (i in 851..1_300) {
            uninterrupted.sample(i)
            resumed.sample(i)
        }
        assertEquals(uninterrupted.power, resumed.power)
        assertEquals(uninterrupted.timeOffsets, resumed.timeOffsets)
        assertEquals(uninterrupted.temperatures, resumed.temperatures)
    }

    @Test fun legacyFullLengthMetadataReplaysTheOldPowerSelection() {
        val expected = (1..721 step 2).map { it.toFloat() } + (722..800).map { it.toFloat() }
        val json = JSONObject().put("powerCount", 800)
            .put("power", JSONArray(expected))
            .put("times", JSONArray((1..800).map { it * 5_000L }))
            .put("temps", JSONArray((1..800).map { it + 20f }))
        val curve = ChargeCurve().apply { restore(json) }
        assertEquals(expected, curve.power)
        assertEquals(expected.map { it.toLong() * 5_000L }, curve.timeOffsets)
        assertEquals(expected.map { it + 20f }, curve.temperatures)
    }

    @Test fun legacyRestartCanLeaveDifferentSamplesWithTheSameColumnLength() {
        // 旧版在第 360 点中断，恢复后只追加了后 366 个点的时间、温度。
        val kept = (1..721 step 2).toList() + (722..726).toList()
        val suffix = 361..726
        assertEquals(kept.size, suffix.count())
        val json = JSONObject().put("powerCount", 726)
            .put("power", JSONArray(kept))
            .put("times", JSONArray(suffix.map { it * 5_000L }))
            .put("temps", JSONArray(suffix.map { it + 20f }))
        val curve = ChargeCurve().apply { restore(json) }
        assertEquals(kept.map { it.toFloat() }, curve.power)
        assertTrue(curve.timeOffsets.isEmpty())
        assertTrue(curve.temperatures.isEmpty())
        curve.sample(727)
        assertTrue(curve.timeOffsets.isEmpty())
        assertTrue(curve.temperatures.isEmpty())
    }

    @Test fun versionedSnapshotsUseSavedLengthAndRejectUnexpectedColumns() {
        val original = ChargeCurve()
        for (i in 1..726) original.sample(i)
        val json = JSONObject().put("powerCount", 726)
        original.writeTo(json)
        assertEquals(1, json.getInt("curveVersion"))
        val resumed = ChargeCurve().apply { restore(json) }
        assertEquals(original.timeOffsets, resumed.timeOffsets)
        assertEquals(original.temperatures, resumed.temperatures)
        json.put("times", JSONArray((1..726).map { it * 5_000L }))
        resumed.restore(json)
        assertTrue(resumed.timeOffsets.isEmpty())
        assertEquals(original.temperatures, resumed.temperatures)
        json.put("curveVersion", 2)
        resumed.restore(json)
        assertEquals(original.power, resumed.power)
        assertTrue(resumed.timeOffsets.isEmpty())
        assertTrue(resumed.temperatures.isEmpty())
    }

    @Test fun partialLegacyColumnsStayAbsentInsteadOfShiftingNewPoints() {
        val curve = ChargeCurve()
        val json = JSONObject().put("power", JSONArray(listOf(1, 2)))
            .put("times", JSONArray(listOf(10)))
        curve.restore(json)
        curve.sample(3)
        assertEquals(listOf(1f, 2f, 3f), curve.power)
        assertTrue(curve.timeOffsets.isEmpty())
        assertTrue(curve.temperatures.isEmpty())
        curve.restore(JSONObject())
        curve.sample(1)
        assertEquals(listOf(5_000L), curve.timeOffsets)
    }

    @Test fun missingTemperatureDoesNotTurnIntoZeroInSavedReports() {
        val curve = ChargeCurve()
        curve.add(5f, 0L, null)
        curve.add(8f, 60_000L, 36.5f)
        val json = JSONObject()
        curve.writeTo(json)
        assertTrue(json.getJSONArray("temps").isNull(0))
        val resumed = ChargeCurve().apply { restore(JSONObject(json.toString())) }
        val record = ChargeRecord(1L, 1L, 20, 30, powerSeries = resumed.power,
            seriesTimesMs = resumed.timeOffsets, temperatureSeries = resumed.temperatures)
        val saved = ChargeRecord.fromJson(JSONObject(record.toJson().toString()))
        assertTrue(saved.temperatureSeries.first().isNaN())
        val report = ChargeReportAnalyzer.analyze(saved)
        assertNull(report.tempRiseC)
        assertEquals(36.5f, report.maxTempC)
        assertEquals(60_000L, report.durationMs)
    }
}
