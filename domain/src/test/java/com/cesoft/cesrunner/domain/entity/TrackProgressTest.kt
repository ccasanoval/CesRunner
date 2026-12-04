package com.cesoft.cesrunner.domain.entity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackProgressTest {

    private fun point(lat: Double, time: Long, accuracy: Float = 5f) =
        TrackPointDto.Empty.copy(latitude = lat, longitude = -3.0, time = time, accuracy = accuracy)

    // ~1.1 m north per 0.00001 degrees of latitude
    private fun near(lat: Double, meters: Double) = lat + meters / 111_195.0

    private val empty = TrackProgress.from(TrackDto(id = 1, timeIni = 5))

    @Test
    fun `from a new track starts with no distance and no points`() {
        assertEquals(TrackProgress(trackId = 1, timeIni = 5, countedDistance = 0.0, lastPoint = null, pointCount = 0), empty)
    }

    @Test
    fun `from an existing track computes distance, start time and last point`() {
        val points = listOf(point(40.000, 100), point(40.001, 200))
        val progress = TrackProgress.from(TrackDto(id = 2, timeIni = 50, points = points))

        assertEquals(100L, progress.timeIni)
        assertEquals(111.19, progress.distance, 0.5)
        assertEquals(points.last(), progress.lastPoint)
        assertEquals(2, progress.pointCount)
    }

    @Test
    fun `the first point sets the start time and adds no distance`() {
        val progress = empty.add(point(40.0, 1000))!!

        assertEquals(1000L, progress.timeIni)
        assertEquals(0.0, progress.distance, 0.0)
        assertEquals(1, progress.pointCount)
    }

    @Test
    fun `next points accumulate distance and keep the start time`() {
        val progress = empty
            .add(point(40.000, 1000))!!
            .add(point(40.001, 2000))!!
            .add(point(40.002, 3000))!!

        assertEquals(1000L, progress.timeIni)
        assertEquals(222.39, progress.distance, 0.5)
        assertEquals(3, progress.pointCount)
        assertEquals(3000L, progress.lastPoint?.time)
    }

    @Test
    fun `a point in the same place as the last one is ignored`() {
        val progress = empty.add(point(40.0, 1000))!!
        assertNull(progress.add(point(40.0, 2000)))
    }

    @Test
    fun `incremental distance matches the distance of the whole track`() {
        val points = (0..20).map { point(40.0 + it * 0.0005, it * 1000L) }
        var progress = empty
        points.forEach { progress = progress.add(it)!! }

        assertEquals(TrackDto.calcDistance(points), progress.distance, 0.0001)
    }

    // Filter 1: inaccurate fixes

    @Test
    fun `a point without accuracy is ignored`() {
        assertNull(empty.add(point(40.0, 1000, accuracy = 0f)))
    }

    @Test
    fun `a point less accurate than the maximum is ignored`() {
        val progress = empty.add(point(40.0, 1000))!!
        assertNull(progress.add(point(40.01, 2000, accuracy = TrackPointDto.MAX_ACCURACY + 1)))
    }

    @Test
    fun `a point as accurate as the maximum is accepted`() {
        assertEquals(1, empty.add(point(40.0, 1000, accuracy = TrackPointDto.MAX_ACCURACY))?.pointCount)
    }

    @Test
    fun `an inaccurate first fix doesn't start the track nor add a jump`() {
        val progress = listOf(
            point(40.002, 1000, accuracy = 80f),// cold start, ~220 m off
            point(40.000, 2000),
            point(40.001, 3000),
        ).fold(empty) { acc, p -> acc.add(p) ?: acc }

        assertEquals(2000L, progress.timeIni)
        assertEquals(111.19, progress.distance, 0.5)
        assertEquals(2, progress.pointCount)
    }

    // Filter 2: GPS jitter

    @Test
    fun `jitter of a stopped receiver doesn't accumulate distance but the points are kept`() {
        val start = 40.0
        val jitter = listOf(0.0, 3.0, -2.0, 4.0, -4.0, 1.0, -3.0, 2.0)// meters, below the 5 m accuracy
        val progress = jitter.foldIndexed(empty) { i, acc, m -> acc.add(point(near(start, m), i * 1000L))!! }

        assertEquals(0.0, progress.countedDistance, 0.0)
        assertEquals(2.0, progress.distance, 0.1)// only the offset of the last point, not the sum of all
        assertEquals(jitter.size, progress.pointCount)
        assertEquals(near(start, 2.0), progress.lastPoint?.latitude)
    }

    @Test
    fun `slow movement is not lost, it counts once it's beyond the accuracy`() {
        // 2 m per fix, accuracy 5 m on both points: every 6th fix is counted, from the last counted point
        val progress = (0..30).fold(empty) { acc, i -> acc.add(point(near(40.0, i * 2.0), i * 1000L))!! }

        assertEquals(60.0, progress.distance, 0.1)
        assertEquals(31, progress.pointCount)
    }

    @Test
    fun `the jitter threshold is the sum of the accuracy of both points`() {
        val start = empty.add(point(40.0, 1000, accuracy = 3f))!!

        assertEquals(0.0, start.add(point(near(40.0, 12.0), 2000, accuracy = 10f))!!.countedDistance, 0.0)
        assertEquals(14.0, start.add(point(near(40.0, 14.0), 2000, accuracy = 10f))!!.countedDistance, 0.1)
    }

    @Test
    fun `progress from a stored track matches the incremental one, jitter included`() {
        val points = listOf(0.0, 3.0, -2.0, 20.0, 22.0, 45.0, 44.0, 70.0)
            .mapIndexed { i, m -> point(near(40.0, m), i * 1000L) }
        val incremental = points.fold(empty) { acc, p -> acc.add(p)!! }
        val restored = TrackProgress.from(TrackDto(id = 1, points = points))

        assertEquals(incremental.distance, restored.distance, 0.0001)
        assertEquals(incremental.distance, TrackDto.calcDistance(points), 0.0001)
        // After a restart, the next point keeps measuring from the same place
        val next = point(near(40.0, 74.0), 9000L)
        assertEquals(incremental.add(next)!!.distance, restored.add(next)!!.distance, 0.0001)
    }

    // Out and back: returning over the same path

    private fun outAndBack(meters: List<Double>) =
        meters.mapIndexed { i, m -> point(near(40.0, m), i * 1000L) }

    @Test
    fun `an out and back route counts both ways, even over the same coordinates`() {
        val out = (0..50).map { it * 20.0 }// 0..1000 m
        val points = outAndBack(out + out.reversed().drop(1))// back over the exact same points
        val progress = points.fold(empty) { acc, p -> acc.add(p)!! }

        assertEquals(2000.0, progress.distance, 1.0)
        assertEquals(points.size, progress.pointCount)
        assertEquals(progress.distance, TrackDto.calcDistance(points), 0.0001)
    }

    @Test
    fun `the turnaround loses at most twice the jitter threshold`() {
        // Turns at 1008 m, only 8 m after the last counted point: within the 10 m threshold
        val out = (0..50).map { it * 20.0 } + 1008.0
        val back = (0..49).map { 990.0 - it * 20.0 }// ends at 10 m, on a counted point
        val progress = outAndBack(out + back).fold(empty) { acc, p -> acc.add(p)!! }

        val real = 1008.0 + 998.0
        val threshold = 5.0 + 5.0
        assertEquals(real - 2 * 8.0, progress.distance, 0.5)
        assertTrue(real - progress.distance <= 2 * threshold)
    }

    @Test
    fun `the last meters before stopping count even when they are within the jitter threshold`() {
        val points = outAndBack(listOf(0.0, 20.0, 40.0, 48.0))
        val progress = points.fold(empty) { acc, p -> acc.add(p)!! }

        assertEquals(40.0, progress.countedDistance, 0.5)
        assertEquals(48.0, progress.distance, 0.5)
        assertEquals(48.0, TrackDto.calcDistance(points), 0.5)
        assertEquals(48.0, TrackProgress.from(TrackDto(id = 1, points = points)).distance, 0.5)
    }

    @Test
    fun `an out and back route that ends near the start counts the last meters`() {
        val out = (0..50).map { it * 20.0 }
        val points = outAndBack(out + out.reversed().drop(1) + -6.0)// stops 6 m past the start
        val progress = points.fold(empty) { acc, p -> acc.add(p)!! }

        assertEquals(2006.0, progress.distance, 0.5)
    }

    @Test
    fun `a stored out and back track restores the same distance`() {
        val points = outAndBack(listOf(0.0, 30.0, 33.0, 60.0, 64.0, 61.0, 40.0, 38.0, 10.0, 0.0))
        val incremental = points.fold(empty) { acc, p -> acc.add(p)!! }

        assertEquals(incremental.distance, TrackProgress.from(TrackDto(id = 1, points = points)).distance, 0.0001)
    }
}
