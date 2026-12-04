package com.cesoft.cesrunner.domain.entity

import com.cesoft.cesrunner.domain.ID_NULL

data class TrackPointDto(
    val id: Long = ID_NULL,
    val latitude: Double,
    val longitude: Double,
    val time: Long,
    val accuracy: Float,
    val provider: String,
    val altitude: Double,
    val bearing: Float,
    val speed: Float,
) {
    fun toLocationDto() = LocationDto(latitude, longitude)
    fun isSamePlace(other: TrackPointDto?) =
        other != null && other.latitude == latitude && other.longitude == longitude
    /// Android reports 0 when the location has no accuracy
    val isAccurate: Boolean
        get() = accuracy > 0f && accuracy <= MAX_ACCURACY
    companion object {
        /// Meters (68% confidence radius). Worse fixes, like the first ones of a cold GPS, are discarded
        const val MAX_ACCURACY = 25f
        val Empty = TrackPointDto(ID_NULL, 0.0, 0.0,
            0, 0f,"",0.0,0f,0f)
    }
}