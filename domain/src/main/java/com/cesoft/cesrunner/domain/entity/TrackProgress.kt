package com.cesoft.cesrunner.domain.entity

/// State of the track being recorded, so each new location doesn't need to reload the whole track
data class TrackProgress(
    val trackId: Long,
    val timeIni: Long,
    /// Distance up to the anchor, see TrackDistance
    val countedDistance: Double,
    val lastPoint: TrackPointDto?,
    val pointCount: Int,
    /// Last point that added distance, see TrackDistance
    val anchor: TrackPointDto? = lastPoint,
) {
    private val measured: TrackDistance
        get() = TrackDistance(countedDistance, anchor, lastPoint)

    /// Distance of the track, including the last meters up to the last point
    val distance: Double
        get() = measured.total

    /// Returns the new progress, or null if the point is inaccurate or in the same place as the last one
    fun add(point: TrackPointDto): TrackProgress? {
        if(!point.isAccurate) return null
        val last = lastPoint
        if(point.isSamePlace(last)) return null
        val next = measured.add(point)
        return copy(
            timeIni = if(last == null) point.time else timeIni,
            countedDistance = next.counted,
            anchor = next.anchor,
            lastPoint = point,
            pointCount = pointCount + 1,
        )
    }

    companion object {
        fun from(track: TrackDto): TrackProgress {
            val measured = TrackDistance.of(track.points)
            return TrackProgress(
                trackId = track.id,
                timeIni = track.points.firstOrNull()?.time ?: track.timeIni,
                countedDistance = measured.counted,
                lastPoint = track.points.lastOrNull(),
                pointCount = track.points.size,
                anchor = measured.anchor,
            )
        }
    }
}
