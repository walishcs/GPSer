package com.gpser.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.TypedValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gpser.model.MovementPoint
import com.gpser.model.RoutePoint
import com.gpser.model.TargetLocation
import com.gpser.ui.CameraCommand
import com.gpser.ui.haptics.GpserHapticEffect
import com.gpser.ui.haptics.performGpserHaptic
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

private class OsmMapHolder {
    var mapView: MapView? = null
    var currentMarker: Marker? = null
    var destinationMarker: Marker? = null
    var routeLine: Polyline? = null
    var traceLine: Polyline? = null
    var waypointMarkers: List<Marker> = emptyList()
    var lastWaypointCoords: List<Pair<Double, Double>> = emptyList()
    var lastActiveState: Boolean? = null
    var activePuckDrawable: Drawable? = null
    var idlePuckDrawable: Drawable? = null
    var waypointDrawable: Drawable? = null
    var lastHandledCommandId: Long = -1L
    var cameraIdleJob: Job? = null
}

@Composable
fun FullScreenOsmMap(
    currentPosition: TargetLocation,
    isSimulationActive: Boolean,
    selectedDestination: TargetLocation?,
    routePoints: List<RoutePoint>,
    customWaypoints: List<RoutePoint>,
    tracePoints: List<MovementPoint>,
    initialLat: Double,
    initialLng: Double,
    initialZoom: Float,
    cameraCommand: CameraCommand?,
    onMapTapped: (Double, Double) -> Unit,
    onCameraMovedByUser: (Double, Double, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val latestOnMapTapped by rememberUpdatedState(onMapTapped)
    val latestOnCameraMoved by rememberUpdatedState(onCameraMovedByUser)
    val holder = remember { OsmMapHolder() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> holder.mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> holder.mapView?.onPause()
                Lifecycle.Event.ON_DESTROY -> holder.mapView?.onDetach()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            holder.cameraIdleJob?.cancel()
            holder.cameraIdleJob = null
            holder.mapView = null
            holder.currentMarker = null
            holder.destinationMarker = null
            holder.routeLine = null
            holder.traceLine = null
            holder.waypointMarkers = emptyList()
            holder.lastWaypointCoords = emptyList()
        }
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            configureOsmdroid(context)
            val activePuck = createCurrentLocationDrawable(context, active = true)
            val idlePuck = createCurrentLocationDrawable(context, active = false)
            val destinationPin = createDestinationPinDrawable(context)
            val waypointDot = createWaypointDrawable(context)

            holder.activePuckDrawable = activePuck
            holder.idlePuckDrawable = idlePuck
            holder.waypointDrawable = waypointDot
            holder.lastActiveState = isSimulationActive
            // Skip re-executing stale camera commands when returning from Settings/Diagnostics
            holder.lastHandledCommandId = cameraCommand?.id ?: -1L

            MapView(context).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                isTilesScaledToDpi = true
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                minZoomLevel = 3.0
                maxZoomLevel = 20.0
                isHorizontalMapRepetitionEnabled = true
                isVerticalMapRepetitionEnabled = false
                controller.setZoom(initialZoom.toDouble().coerceIn(3.0, 20.0))
                controller.setCenter(GeoPoint(initialLat, initialLng))

                val eventsOverlay = MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            if (p != null) {
                                this@apply.performGpserHaptic(GpserHapticEffect.BUTTON_TAP)
                                latestOnMapTapped(p.latitude, p.longitude)
                            }
                            return true
                        }

                        override fun longPressHelper(p: GeoPoint?): Boolean {
                            if (p != null) {
                                this@apply.performGpserHaptic(GpserHapticEffect.LONG_PRESS)
                                latestOnMapTapped(p.latitude, p.longitude)
                            }
                            return true
                        }
                    },
                )
                overlays.add(eventsOverlay)

                val planned = Polyline(this).apply {
                    outlinePaint.color = AndroidColor.parseColor("#1C1C1E")
                    outlinePaint.strokeWidth = dpToPx(context, 4.5f)
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                    outlinePaint.isAntiAlias = true
                }
                overlays.add(planned)
                holder.routeLine = planned

                val trace = Polyline(this).apply {
                    outlinePaint.color = AndroidColor.parseColor("#8E8E93")
                    outlinePaint.strokeWidth = dpToPx(context, 3.5f)
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                    outlinePaint.isAntiAlias = true
                }
                overlays.add(trace)
                holder.traceLine = trace

                val current = Marker(this).apply {
                    position = GeoPoint(currentPosition.latitude, currentPosition.longitude)
                    icon = if (isSimulationActive) activePuck else idlePuck
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setInfoWindow(null)
                }
                overlays.add(current)
                holder.currentMarker = current

                val dest = Marker(this).apply {
                    icon = destinationPin
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    setInfoWindow(null)
                    isEnabled = false
                }
                overlays.add(dest)
                holder.destinationMarker = dest

                addMapListener(
                    object : MapListener {
                        override fun onScroll(event: ScrollEvent): Boolean {
                            scheduleCameraIdleReport(this@apply)
                            return false
                        }

                        override fun onZoom(event: ZoomEvent): Boolean {
                            scheduleCameraIdleReport(this@apply)
                            return false
                        }

                        private fun scheduleCameraIdleReport(view: MapView) {
                            holder.cameraIdleJob?.cancel()
                            holder.cameraIdleJob = scope.launch {
                                delay(300L)
                                if (!view.isAttachedToWindow) return@launch
                                val center = view.mapCenter
                                latestOnCameraMoved(
                                    center.latitude,
                                    center.longitude,
                                    view.zoomLevelDouble.toFloat(),
                                )
                            }
                        }
                    },
                )
                holder.mapView = this
            }
        },
        update = { mapView ->
            // 1. Current position puck (reuses cached drawables)
            holder.currentMarker?.apply {
                position = GeoPoint(currentPosition.latitude, currentPosition.longitude)
                if (holder.lastActiveState != isSimulationActive) {
                    holder.lastActiveState = isSimulationActive
                    icon = if (isSimulationActive) holder.activePuckDrawable else holder.idlePuckDrawable
                }
            }

            // 2. Destination pin
            holder.destinationMarker?.apply {
                if (selectedDestination != null) {
                    position = GeoPoint(selectedDestination.latitude, selectedDestination.longitude)
                    isEnabled = true
                } else {
                    isEnabled = false
                }
            }

            // 3. Route & trace lines
            holder.routeLine?.setPoints(routePoints.map { GeoPoint(it.lat, it.lng) })
            holder.traceLine?.setPoints(tracePoints.map { GeoPoint(it.lat, it.lng) })

            // 4. Custom waypoints (only rebuild overlays when coordinates actually changed)
            val nextWaypointCoords = if (customWaypoints.size > 1) {
                customWaypoints.drop(1).map { it.lat to it.lng }
            } else {
                emptyList()
            }
            if (nextWaypointCoords != holder.lastWaypointCoords) {
                if (holder.waypointMarkers.isNotEmpty()) {
                    mapView.overlays.removeAll(holder.waypointMarkers.toSet())
                }
                val dotDrawable = holder.waypointDrawable
                val created = nextWaypointCoords.map { (lat, lng) ->
                    Marker(mapView).apply {
                        position = GeoPoint(lat, lng)
                        icon = dotDrawable
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setInfoWindow(null)
                    }
                }
                if (created.isNotEmpty()) {
                    mapView.overlays.addAll(created)
                }
                holder.waypointMarkers = created
                holder.lastWaypointCoords = nextWaypointCoords
            }

            // 5. Execute explicit one-shot camera command only once
            if (cameraCommand != null && cameraCommand.id != holder.lastHandledCommandId) {
                holder.lastHandledCommandId = cameraCommand.id
                when (cameraCommand) {
                    is CameraCommand.AnimateTo -> {
                        val target = GeoPoint(cameraCommand.latitude, cameraCommand.longitude)
                        if (cameraCommand.zoom != null) {
                            mapView.controller.animateTo(
                                target,
                                cameraCommand.zoom.coerceIn(3.0, 20.0),
                                420L,
                            )
                        } else {
                            mapView.controller.animateTo(target)
                        }
                    }

                    is CameraCommand.ZoomBy -> {
                        val nextZoom = (mapView.zoomLevelDouble + cameraCommand.delta).coerceIn(3.0, 20.0)
                        mapView.controller.zoomTo(nextZoom, 220L)
                    }

                    is CameraCommand.FitPoints -> {
                        val geoPoints = cameraCommand.points
                            .filter { (lat, lng) -> lat in -85.0..85.0 && lng in -180.0..180.0 }
                            .map { (lat, lng) -> GeoPoint(lat, lng) }
                        if (geoPoints.size >= 2) {
                            mapView.post {
                                if (!mapView.isAttachedToWindow || mapView.width <= 0 || mapView.height <= 0) {
                                    return@post
                                }
                                runCatching {
                                    val box = BoundingBox.fromGeoPointsSafe(geoPoints)
                                    val latSpan = (box.latNorth - box.latSouth).coerceAtLeast(0.002)
                                    val lonSpan = (box.lonEast - box.lonWest).coerceAtLeast(0.002)
                                    val padded = BoundingBox(
                                        (box.latNorth + latSpan * 0.25).coerceAtMost(85.0),
                                        (box.lonEast + lonSpan * 0.25).coerceAtMost(180.0),
                                        (box.latSouth - latSpan * 0.25).coerceAtLeast(-85.0),
                                        (box.lonWest - lonSpan * 0.25).coerceAtLeast(-180.0),
                                    )
                                    mapView.zoomToBoundingBox(
                                        padded,
                                        true,
                                        dpToPx(mapView.context, 64f).toInt(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            mapView.invalidate()
        },
        onRelease = { mapView ->
            holder.cameraIdleJob?.cancel()
            holder.cameraIdleJob = null
            mapView.onPause()
            mapView.onDetach()
        },
    )
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    config.userAgentValue = "${context.packageName}/0.1.0"
    val cacheDir = File(context.cacheDir, "osmdroid")
    if (!cacheDir.exists()) {
        cacheDir.mkdirs()
    }
    config.osmdroidBasePath = cacheDir
    config.osmdroidTileCache = File(cacheDir, "tiles")
}

private fun createCurrentLocationDrawable(context: Context, active: Boolean): Drawable {
    val size = dpToPx(context, 36f).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (active) AndroidColor.parseColor("#291C1C1E") else AndroidColor.parseColor("#1F8E8E93")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.48f, haloPaint)

    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.27f, whitePaint)

    val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (active) AndroidColor.parseColor("#1C1C1E") else AndroidColor.parseColor("#8E8E93")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.19f, centerPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createDestinationPinDrawable(context: Context): Drawable {
    val width = dpToPx(context, 28f).toInt().coerceAtLeast(20)
    val height = dpToPx(context, 36f).toInt().coerceAtLeast(28)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f
    val headRadius = width * 0.42f
    val headCy = headRadius + 2f

    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#1C1C1E")
        style = Paint.Style.FILL
    }
    val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#1C1C1E")
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(context, 3f)
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawLine(cx, headCy + headRadius * 0.7f, cx, height - 3f, stemPaint)
    canvas.drawCircle(cx, headCy, headRadius, pinPaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, headCy, headRadius * 0.38f, dotPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createWaypointDrawable(context: Context): Drawable {
    val size = dpToPx(context, 16f).toInt().coerceAtLeast(12)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f

    val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#3A3A3C")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(c, c, size * 0.46f, outer)
    canvas.drawCircle(c, c, size * 0.30f, inner)
    return BitmapDrawable(context.resources, bitmap)
}

private fun dpToPx(context: Context, dp: Float): Float {
    return TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp,
        context.resources.displayMetrics,
    )
}
