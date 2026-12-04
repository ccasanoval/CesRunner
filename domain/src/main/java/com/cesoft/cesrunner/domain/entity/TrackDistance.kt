package com.cesoft.cesrunner.domain.entity

/// Distance along a track that ignores the jitter of the GPS.
/// A point only adds distance once it's farther from the last counted point (anchor) than the
/// sum of the accuracy of both: a stopped runner adds (almost) nothing, and a slow one isn't lost, because the next
/// points keep being measured from the anchor until they are beyond the noise.
/// Points without accuracy (e.g. imported GPX) always count.
data class TrackDistance(
    val counted: Double = 0.0,
    val anchor: TrackPointDto? = null,
    val last: TrackPointDto? = anchor,
) {
    /// Counted distance plus the stretch from the anchor to the last point, so the meters before
    /// stopping aren't lost. It never accumulates jitter: the stretch is replaced, not added, and is
    /// at most the jitter threshold
    val total: Double
        get() = counted + tail()

    fun add(point: TrackPointDto): TrackDistance {
        val anchor = anchor ?: return TrackDistance(counted, point, point)
        val delta = distance(anchor, point)
        // Accuracy is the 68% radius of one fix; the distance between two noisy fixes spreads more,
        // so the max of both would still let ~half of the jitter through
        val noise = anchor.accuracy.coerceAtLeast(0f) + point.accuracy.coerceAtLeast(0f)
        return if(delta > noise) TrackDistance(counted + delta, point, point) else copy(last = point)
    }

    private fun tail(): Double {
        val anchor = anchor ?: return 0.0
        val last = last ?: return 0.0
        return distance(anchor, last)
    }

    companion object {
        fun of(points: List<TrackPointDto>): TrackDistance =
            points.fold(TrackDistance()) { distance, point -> distance.add(point) }

        private fun distance(a: TrackPointDto, b: TrackPointDto) =
            a.toLocationDto().distanceTo(b.toLocationDto())
    }
}
