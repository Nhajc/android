package com.nhajc.android.ui.musicmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nhajc.android.R
import com.nhajc.android.data.model.MusicMapRegionStatus
import com.nhajc.android.data.model.MusicRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

private val MAP_COLORS = arrayOf("#52617A", "#397BAB", "#219DAB", "#20C39B", "#F1CC65")

@Composable
fun VietnamMap(
    regions: List<MusicRegion>,
    statuses: List<MusicMapRegionStatus>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val onPick by rememberUpdatedState(onSelect)
    val geo by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("music-map/vietnam-provinces.geojson").bufferedReader().use { it.readText() }
        }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (geo == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val mapView = remember(context) {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(Bundle()) }
    }
    DisposableEffect(mapView, owner) {
        var started = false
        var resumed = false
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            if (!destroyed) {
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        mapView.onStart()
                        started = true
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        mapView.onResume()
                        resumed = true
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        if (resumed) mapView.onPause()
                        resumed = false
                    }

                    Lifecycle.Event.ON_STOP -> {
                        if (started) mapView.onStop()
                        started = false
                    }

                    Lifecycle.Event.ON_DESTROY -> {
                        mapView.onDestroy()
                        destroyed = true
                    }

                    else -> Unit
                }
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                if (resumed) mapView.onPause()
                if (started) mapView.onStop()
                mapView.onDestroy()
            }
        }
    }
    Box(modifier) {
        AndroidView(factory = {
            mapView.apply {
                addOnDidFailLoadingMapListener { failed = true }
                getMapAsync { native ->
                    map = native
                    native.uiSettings.setAllGesturesEnabled(interactive)
                    native.uiSettings.isRotateGesturesEnabled = false
                    native.uiSettings.isTiltGesturesEnabled = false
                    native.setMinZoomPreference(3.0)
                    native.setMaxZoomPreference(10.0)
                    native.setStyle(
                        Style.Builder().fromJson(
                            """{"version":8,"sources":{},"layers":[{"id":"ocean","type":"background","paint":{"background-color":"#142238"}}]}"""
                        )
                    ) { style ->
                        style.addSource(GeoJsonSource("vn-regions", requireNotNull(geo)))
                        style.addLayer(
                            FillLayer(
                                "vn-fill",
                                "vn-regions"
                            ).withProperties(fillColor(MAP_COLORS[0]), fillOpacity(0.92f))
                        )
                        style.addLayer(
                            LineLayer("vn-outline", "vn-regions").withProperties(lineColor("#D3E3ED"), lineWidth(0.7f))
                        )
                        style.addLayer(
                            LineLayer("vn-selection", "vn-regions").withFilter(
                                Expression.eq(Expression.get("code"), Expression.literal(selected))
                            ).withProperties(lineColor("#FFFFFF"), lineWidth(3.0f))
                        )
                        val labels = JSONArray()
                        for (region in regions) {
                            style.addImage(
                                "label-" + region.code,
                                textBitmap(
                                    region.name
                                        .removePrefix("Tỉnh ").replace("Thành phố ", "TP. ")
                                )
                            )
                            labels.put(
                                JSONObject().put("type", "Feature")
                                    .put("properties", JSONObject().put("code", region.code))
                                    .put(
                                        "geometry",
                                        JSONObject().put("type", "Point").put(
                                            "coordinates",
                                            JSONArray().put(region.centerLon).put(region.centerLat)
                                        )
                                    )
                            )
                        }
                        // Explicit island labels remain associated with the province codes.
                        for ((code, name, lon, lat) in listOf(
                            listOf("48", "Hoàng Sa", 112.0, 16.5),
                            listOf("56", "Trường Sa", 114.2, 10.3)
                        )) {
                            val key = "island-" + code
                            style.addImage(key, textBitmap(name.toString()))
                            labels.put(
                                JSONObject().put("type", "Feature")
                                    .put("properties", JSONObject().put("code", code).put("label", key))
                                    .put(
                                        "geometry",
                                        JSONObject().put("type", "Point")
                                            .put("coordinates", JSONArray().put(lon).put(lat))
                                    )
                            )
                        }
                        style.addSource(
                            GeoJsonSource(
                                "vn-labels-source",
                                JSONObject().put("type", "FeatureCollection")
                                    .put("features", labels).toString()
                            )
                        )
                        style.addLayer(
                            SymbolLayer("vn-labels", "vn-labels-source").withProperties(
                                iconImage(
                                    Expression.coalesce(
                                        Expression.get("label"),
                                        Expression.concat(Expression.literal("label-"), Expression.get("code"))
                                    )
                                ),
                                iconSize(0.6f),
                                iconAllowOverlap(false),
                                iconIgnorePlacement(false)
                            )
                        )
                        native.addOnMapClickListener { point ->
                            val hits = native.queryRenderedFeatures(
                                native.projection.toScreenLocation(point),
                                "vn-labels",
                                "vn-fill"
                            )
                            hits.firstOrNull()?.getStringProperty("code")?.let { onPick(it) }
                            hits.isNotEmpty()
                        }
                        ready = true
                    }
                }
            }
        }, modifier = Modifier.fillMaxSize())
        if (failed) Text(stringResource(R.string.music_map_render_error), Modifier.align(Alignment.Center))
    }
    LaunchedEffect(ready, statuses) {
        if (!ready) return@LaunchedEffect
        val updated = withContext(Dispatchers.Default) {
            val intensityByRegion = statuses.associate { it.code to it.intensity.coerceIn(0, 4) }
            val root = JSONObject(requireNotNull(geo))
            val features = root.getJSONArray("features")
            for (i in 0 until features.length()) {
                val p = features.getJSONObject(i).getJSONObject("properties")
                p.put("intensity", intensityByRegion[p.getString("code")] ?: 0)
            }
            root.toString()
        }
        withContext(Dispatchers.Main.immediate) {
            map?.style?.getSourceAs<GeoJsonSource>("vn-regions")?.setGeoJson(updated)
            map?.style?.getLayerAs<FillLayer>("vn-fill")?.setProperties(
                fillColor(
                    Expression.match(
                        Expression.get("intensity"),
                        Expression.color(android.graphics.Color.parseColor(MAP_COLORS[0])),
                        *MAP_COLORS.drop(1).mapIndexed { index, color ->
                            Expression.stop(index + 1, Expression.color(android.graphics.Color.parseColor(color)))
                        }.toTypedArray()
                    )
                )
            )
        }
    }
    LaunchedEffect(ready, selected) {
        if (!ready) return@LaunchedEffect
        withContext(Dispatchers.Main.immediate) {
            map?.style?.getLayerAs<LineLayer>(
                "vn-selection"
            )?.setFilter(Expression.eq(Expression.get("code"), Expression.literal(selected)))
            val region = regions.firstOrNull { it.code == selected }
            val bounds = if (region == null) {
                LatLngBounds.from(24.0, 118.0, 6.0, 101.5)
            } else {
                LatLngBounds.from(region.north, region.east, region.south, region.west)
            }
            map?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 30), 500)
        }
    }
}

private fun textBitmap(text: String): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 23f
        typeface = Typeface.DEFAULT_BOLD
        color = android.graphics.Color.WHITE
        setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
    }
    val bitmap = Bitmap.createBitmap(paint.measureText(text).toInt() + 14, 36, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).drawText(text, 7f, 26f, paint)
    return bitmap
}
