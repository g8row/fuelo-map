package net.fuelo.testapp.ui.map

import android.graphics.Color
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import net.fuelo.testapp.data.BrandLogoLoader
import net.fuelo.testapp.model.GeoBounds
import net.fuelo.testapp.model.GeoPointData
import net.fuelo.testapp.model.MapStation
import net.fuelo.testapp.ui.CameraCommand
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"
private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"

private const val USER_SOURCE_ID = "fuelo-user-source"
private const val USER_LAYER_ID = "fuelo-user-layer"
private const val USER_ICON_ID = "fuelo-user-icon"

private const val STATIONS_SOURCE_ID = "fuelo-stations-source"
private const val STATIONS_LAYER_ID = "fuelo-stations-layer"

@Composable
fun OsmMapView(
    stations: List<MapStation>,
    selectedStationId: Int?,
    cheapestStationId: Int?,
    userLocation: GeoPointData?,
    cameraCommand: CameraCommand?,
    isDarkMap: Boolean,
    onViewportChanged: (GeoBounds, Int, Boolean) -> Unit,
    onStationClick: (MapStation) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accentColorInt = MaterialTheme.colorScheme.primary.toArgb()
    val onAccentColorInt = MaterialTheme.colorScheme.onPrimary.toArgb()

    val currentStations by rememberUpdatedState(stations)
    val currentOnViewportChanged by rememberUpdatedState(onViewportChanged)
    val currentOnStationClick by rememberUpdatedState(onStationClick)

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var logoVersion by remember { mutableIntStateOf(0) }
    val registeredIcons = remember { mutableSetOf<String>() }

    // Prefetch brand logos for stations in view so map pills show real brand PNGs
    LaunchedEffect(stations) {
        val uniqueLogos = stations
            .asSequence()
            .filter { !it.isCluster }
            .map { it.logo }
            .distinct()
            .filter { BrandLogoLoader.getCached(it) == null }
            .toList()
        if (uniqueLogos.isNotEmpty()) {
            var loadedAny = false
            coroutineScope {
                uniqueLogos.map { slug ->
                    async {
                        if (BrandLogoLoader.loadLogo(context, slug) != null) {
                            loadedAny = true
                        }
                    }
                }.awaitAll()
            }
            if (loadedAny) {
                logoVersion++
            }
        }
    }

    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply {
            clipToOutline = true
            clipChildren = true
            setBackgroundColor(Color.parseColor("#11161F"))
            onCreate(null)
            getMapAsync { map ->
                map.uiSettings.apply {
                    isLogoEnabled = false
                    isAttributionEnabled = false
                    isCompassEnabled = true
                    isRotateGesturesEnabled = true
                    isTiltGesturesEnabled = true
                }
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(42.6498435, 23.3630622))
                    .zoom(13.0)
                    .build()

                var lastMoveWasUserGesture = false
                map.addOnCameraMoveStartedListener { reason ->
                    lastMoveWasUserGesture =
                        reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE
                }

                map.addOnCameraIdleListener {
                    val region = map.projection.visibleRegion.latLngBounds
                    val bounds = GeoBounds(
                        latMin = region.latitudeSouth,
                        latMax = region.latitudeNorth,
                        lonMin = region.longitudeWest,
                        lonMax = region.longitudeEast
                    )
                    // MapLibre zoom is ~0.5-1.0 lower than OSM 256px zoom for equivalent scale
                    val effectiveZoom = (map.cameraPosition.zoom + 1.0).toInt().coerceIn(5, 19)
                    val userInitiated = lastMoveWasUserGesture
                    lastMoveWasUserGesture = false
                    currentOnViewportChanged(bounds, effectiveZoom, userInitiated)
                }

                map.addOnMapClickListener { latLng ->
                    val screenPt = map.projection.toScreenLocation(latLng)
                    val hitBox = RectF(
                        screenPt.x - 28f,
                        screenPt.y - 28f,
                        screenPt.x + 28f,
                        screenPt.y + 28f
                    )
                    val features = map.queryRenderedFeatures(hitBox, STATIONS_LAYER_ID)
                    val top = features.firstOrNull() ?: return@addOnMapClickListener false
                    val id = top.getNumberProperty("stationId")?.toInt()
                        ?: return@addOnMapClickListener false
                    val matched = currentStations.find { it.id == id }
                        ?: return@addOnMapClickListener false
                    currentOnStationClick(matched)
                    true
                }

                mapLibreMap = map
            }
        }
    }

    // Load or switch dark/light OpenFreeMap vector style
    LaunchedEffect(mapLibreMap, isDarkMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val styleUrl = if (isDarkMap) STYLE_DARK else STYLE_LIGHT
        loadedStyle = null
        registeredIcons.clear()
        map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
            if (isDarkMap) {
                applyColoredDarkTerrainTheme(style)
            }
            style.addImage(USER_ICON_ID, MarkerIconFactory.createUserLocationBitmap(context))
            style.addSource(GeoJsonSource(USER_SOURCE_ID))
            style.addLayer(
                SymbolLayer(USER_LAYER_ID, USER_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(USER_ICON_ID),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER)
                )
            )

            style.addSource(GeoJsonSource(STATIONS_SOURCE_ID))
            style.addLayer(
                SymbolLayer(STATIONS_LAYER_ID, STATIONS_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.symbolSortKey(Expression.get("zOrder"))
                )
            )
            loadedStyle = style
        }
    }

    // Update user location dot
    LaunchedEffect(loadedStyle, userLocation) {
        val style = loadedStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(USER_SOURCE_ID) ?: return@LaunchedEffect
        if (userLocation != null) {
            source.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(userLocation.lon, userLocation.lat))
            )
        } else {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Update gas station & cluster markers
    LaunchedEffect(loadedStyle, stations, selectedStationId, cheapestStationId, isDarkMap, accentColorInt, logoVersion) {
        val style = loadedStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(STATIONS_SOURCE_ID) ?: return@LaunchedEffect

        val activeIconKeys = HashSet<String>(stations.size)
        val features = ArrayList<Feature>(stations.size)
        for (station in stations) {
            val iconKey = if (station.isCluster) {
                val key = MarkerIconFactory.clusterIconKey(station.clusterCount, accentColorInt)
                if (registeredIcons.add(key)) {
                    style.addImage(
                        key,
                        MarkerIconFactory.createClusterBitmap(
                            context = context,
                            count = station.clusterCount,
                            accentColor = accentColorInt,
                            onAccentColor = onAccentColorInt
                        )
                    )
                }
                key
            } else {
                val isCheapest = station.id == cheapestStationId
                val isSelected = station.id == selectedStationId
                val logoBmp = BrandLogoLoader.getCached(station.logo)
                val key = MarkerIconFactory.stationIconKey(
                    logo = station.logo,
                    priceText = station.formattedPrice,
                    isCheapest = isCheapest,
                    isSelected = isSelected,
                    isDarkMap = isDarkMap,
                    accentColor = accentColorInt,
                    hasLogoBitmap = logoBmp != null
                )
                if (registeredIcons.add(key)) {
                    style.addImage(
                        key,
                        MarkerIconFactory.createStationBitmap(
                            context = context,
                            logo = station.logo,
                            priceText = station.formattedPrice,
                            isCheapest = isCheapest,
                            isSelected = isSelected,
                            isDarkMap = isDarkMap,
                            accentColor = accentColorInt,
                            onAccentColor = onAccentColorInt,
                            logoBitmap = logoBmp
                        )
                    )
                }
                key
            }
            activeIconKeys.add(iconKey)

            val zOrder = when {
                station.id == selectedStationId -> 3
                station.id == cheapestStationId -> 2
                station.isCluster -> 0
                else -> 1
            }

            val feature = Feature.fromGeometry(Point.fromLngLat(station.lon, station.lat)).apply {
                addNumberProperty("stationId", station.id)
                addStringProperty("icon", iconKey)
                addNumberProperty("zOrder", zOrder)
            }
            features.add(feature)
        }

        source.setGeoJson(FeatureCollection.fromFeatures(features))

        // Prune unused GPU sprite images if atlas grows large during long panning sessions
        if (registeredIcons.size > 120) {
            val staleKeys = registeredIcons.filter { it !in activeIconKeys }
            for (stale in staleKeys) {
                style.removeImage(stale)
                registeredIcons.remove(stale)
            }
        }
    }

    // Animate camera on explicit commands (My Location, City jump, Station tap, Cluster tap)
    LaunchedEffect(mapLibreMap, cameraCommand?.nonce) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val cmd = cameraCommand ?: return@LaunchedEffect
        // Adjust zoom slightly for MapLibre's 512px tile scale vs OSM 256px
        val mlZoom = (cmd.zoom - 0.8).coerceIn(5.0, 18.0)
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(cmd.lat, cmd.lon), mlZoom),
            450
        )
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.clipToBounds()
    )
}

/**
 * Enhances OpenFreeMap's monochrome dark style with Google Maps Dark Mode terrain colors:
 * deep navy-slate land, dark forest-green parks & woods, rich dark-blue rivers/lakes,
 * cool slate buildings, and warm amber-gold motorways.
 */
private fun applyColoredDarkTerrainTheme(style: Style) {
    style.getLayerAs<BackgroundLayer>("background")
        ?.setProperties(PropertyFactory.backgroundColor(Color.parseColor("#141B24")))

    style.getLayerAs<FillLayer>("landuse_residential")
        ?.setProperties(PropertyFactory.fillColor(Color.parseColor("#19222F")))

    style.getLayerAs<FillLayer>("landcover_wood")
        ?.setProperties(PropertyFactory.fillColor(Color.parseColor("#143326")))

    style.getLayerAs<FillLayer>("landuse_park")
        ?.setProperties(PropertyFactory.fillColor(Color.parseColor("#183E2E")))

    style.getLayerAs<FillLayer>("water")
        ?.setProperties(PropertyFactory.fillColor(Color.parseColor("#0F2D52")))

    style.getLayerAs<LineLayer>("waterway")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#18457A")))

    style.getLayerAs<SymbolLayer>("water_name")
        ?.setProperties(PropertyFactory.textColor(Color.parseColor("#60A5FA")))

    style.getLayerAs<FillLayer>("building")
        ?.setProperties(
            PropertyFactory.fillColor(Color.parseColor("#212B3B")),
            PropertyFactory.fillOutlineColor(Color.parseColor("#2A3649"))
        )

    style.getLayerAs<LineLayer>("highway_minor")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#2B3749")))

    style.getLayerAs<LineLayer>("highway_major_casing")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#202938")))

    style.getLayerAs<LineLayer>("highway_major_inner")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#3B4B63")))

    style.getLayerAs<LineLayer>("highway_major_subtle")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#334155")))

    style.getLayerAs<LineLayer>("highway_motorway_casing")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#544020")))

    style.getLayerAs<LineLayer>("highway_motorway_inner")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#8A6932")))

    style.getLayerAs<LineLayer>("highway_motorway_subtle")
        ?.setProperties(PropertyFactory.lineColor(Color.parseColor("#735728")))

    style.getLayerAs<SymbolLayer>("highway_name_other")
        ?.setProperties(PropertyFactory.textColor(Color.parseColor("#CBD5E1")))

    style.getLayerAs<SymbolLayer>("highway_name_motorway")
        ?.setProperties(PropertyFactory.textColor(Color.parseColor("#FDE68A")))
}
