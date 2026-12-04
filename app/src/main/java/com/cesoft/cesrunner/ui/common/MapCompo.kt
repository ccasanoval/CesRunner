package com.cesoft.cesrunner.ui.common

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.cesoft.cesrunner.domain.entity.LocationDto
import com.cesoft.cesrunner.domain.entity.TrackPointDto
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay


@SuppressLint("UseCompatLoadingForDrawables")
@Composable
fun MapCompo(
    context : Context,
    mapView: MapView,
    trackPoints: List<TrackPointDto>,
    modifier: Modifier = Modifier,
    location: LocationDto? = null,
    doZoom: Boolean = false
) {
    //Without Scaffold the osmdroid map draws outside its AndroidView limits
    Scaffold(modifier = modifier) { innerPadding ->
        AndroidView(
            factory = { mapView },
            // osmdroid draws overlays (route, markers) beyond its bounds, e.g. when the route grows
            // out of the visible area while tracking: they would cover the data above the map
            modifier = Modifier.padding(innerPadding).clipToBounds()
        ) { view ->
            view.overlays.removeAll { true }

            val locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(context), mapView)
            locationOverlay.enableMyLocation()
            view.overlays.add(locationOverlay)
            //view.controller.setCenter(locationOverlay.myLocation)

            val points = trackPoints.map { p -> GeoPoint(p.latitude, p.longitude) }

            val iIni = context.getDrawable(android.R.drawable.star_off)
            iIni?.setTint(Color.Green.toArgb())
            val iEnd = context.getDrawable(android.R.drawable.star_on)
            iEnd?.setTint(Color.Red.toArgb())
            points.firstOrNull()?.let { addMarker(view, it, iIni) }
            points.lastOrNull()?.let { addMarker(view, it, iEnd) }

            val polyline = Polyline(mapView)
            polyline.isGeodesic = true
            polyline.setPoints(points)
            view.overlays.add(polyline)
            points.lastOrNull()?.let { view.controller.setCenter(it) }

            if(doZoom) view.zoomToBoundingBox(polyline.bounds, false)
            view.addOnFirstLayoutListener { _, _, _, _, _ ->//v, left, top, right, bottom ->
                if (points.isEmpty()) {
                    //view.controller.setCenter(locationOverlay.myLocation)
                    location?.let { view.controller.setCenter(GeoPoint(it.latitude, it.longitude)) }
                } else {
                    view.zoomToBoundingBox(polyline.bounds, false)
                }
                //view.invalidate()
            }
        }
    }
}

@Composable
fun rememberMapCompo(context : Context): MapView {
    val pack = context.packageName
    val prefs = context.getSharedPreferences(pack+"OSM", Context.MODE_PRIVATE)
    Configuration.getInstance().load(context, prefs)
    val mapView = remember { MapView(context) }
    DisposableEffect(Unit) {
        onDispose {
            mapView.onDetach()
        }
    }
    return mapView.apply { initMap(this) }
}

private fun initMap(mapView: MapView) {
    mapView.apply {
        isHorizontalMapRepetitionEnabled = false
        isVerticalMapRepetitionEnabled = false
        setMultiTouchControls(true)
        val tileSystem = MapView.getTileSystem()
        setScrollableAreaLimitDouble(
            BoundingBox(
                tileSystem.maxLatitude, tileSystem.maxLongitude, // top-left
                tileSystem.minLatitude, tileSystem.minLongitude  // bottom-right
            )
        )
        minZoomLevel = 5.0
        maxZoomLevel = 24.0
        controller.setZoom(20.0)
    }
}

fun addMarker(
    mapView : MapView,
    geoPoint: GeoPoint,
    icon: Drawable?=null,
    title: String?=null,
    snippet : String?=null,
    //onClick: (Marker, MapView) -> Boolean
    onClick: (() -> Unit)? = null
): Marker {
    val marker = Marker(mapView)
    marker.position = geoPoint
    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
    marker.infoWindow = null
    marker.setOnMarkerClickListener { _, _ -> //onClick(m, v)
        onClick?.let {
            it()
            true
        } ?: run { false }
    }

    title?.let { marker.title = it }
    snippet?.let { marker.snippet = it }
    icon?.let { marker.icon = it }

    mapView.overlays.add(marker)
    return marker
}
