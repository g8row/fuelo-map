package net.fuelo.testapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import net.fuelo.testapp.data.CityGeocoder
import net.fuelo.testapp.data.FueloRepository
import net.fuelo.testapp.model.CityOption
import net.fuelo.testapp.model.DEFAULT_BULGARIAN_CITIES
import net.fuelo.testapp.model.FuelType
import net.fuelo.testapp.model.GeoBounds
import net.fuelo.testapp.model.GeoPointData
import net.fuelo.testapp.model.ListMode
import net.fuelo.testapp.model.MapStation
import net.fuelo.testapp.model.SortOrder
import net.fuelo.testapp.model.StationFuelPrice
import net.fuelo.testapp.model.StationPriceDetail
import net.fuelo.testapp.model.boundsAroundPoint
import net.fuelo.testapp.model.haversineKm
import java.util.concurrent.ConcurrentHashMap

data class CameraCommand(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
    val nonce: Long = System.nanoTime()
)

data class FueloUiState(
    val selectedFuel: FuelType = FuelType.GASOLINE,
    val listMode: ListMode = ListMode.MAP_VIEW,
    val sortOrder: SortOrder = SortOrder.CHEAPEST,
    val radiusKm: Double = 10.0,
    val userLocation: GeoPointData? = null,
    val hasLocationPermission: Boolean = false,
    val selectedCity: CityOption? = null,
    val cityQuery: String = "",
    val citySearchResults: List<CityOption> = emptyList(),
    val isSearchingCity: Boolean = false,
    val isSearchActive: Boolean = false,
    val mapStations: List<MapStation> = emptyList(),
    val listStations: List<MapStation> = emptyList(),
    val hasOnlyClustersInView: Boolean = false,
    val cheapestStationId: Int? = null,
    val selectedStation: MapStation? = null,
    val selectedStationAllPrices: List<StationFuelPrice> = emptyList(),
    val isLoadingAllPrices: Boolean = false,
    val cameraCommand: CameraCommand? = null,
    val isLoadingMap: Boolean = false,
    val pricesLoadedCount: Int = 0,
    val pricesTotalCount: Int = 0,
    val listResetNonce: Long = 0L,
    val errorMessage: String? = null
) {
    val anchorPoint: GeoPointData
        get() = when {
            listMode == ListMode.CITY && selectedCity != null ->
                GeoPointData(selectedCity.lat, selectedCity.lon)
            userLocation != null -> userLocation
            else -> DEFAULT_ANCHOR
        }

    companion object {
        // Default Sofia Mladost coordinates from m.fuelo.net URL
        val DEFAULT_ANCHOR = GeoPointData(42.6498435, 23.3630622)
    }
}

class FueloViewModel(
    private val repository: FueloRepository = FueloRepository(),
    private val geocoder: CityGeocoder = CityGeocoder()
) : ViewModel() {

    private val _uiState = MutableStateFlow(FueloUiState())
    val uiState: StateFlow<FueloUiState> = _uiState.asStateFlow()

    private var lastViewportBounds: GeoBounds? = null
    private var lastViewportZoom: Int = 14
    private var hasCenteredOnUserOnce = false

    private var mapFetchJob: Job? = null
    private var priceEnrichJob: Job? = null
    private var citySearchJob: Job? = null
    private var allPricesJob: Job? = null
    private var singleDetailJob: Job? = null

    private val detailMap = ConcurrentHashMap<Int, StationPriceDetail>()
    private var rawMapStations: List<MapStation> = emptyList()
    private var rawRadiusStations: List<MapStation> = emptyList()

    init {
        val initial = FueloUiState.DEFAULT_ANCHOR
        _uiState.update {
            it.copy(
                cameraCommand = CameraCommand(initial.lat, initial.lon, 13.5)
            )
        }
        loadAroundAnchor(initial, radiusKm = 5.0, zoom = 14)
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
    }

    fun onUserLocationUpdated(location: GeoPointData) {
        val shouldCenter = !hasCenteredOnUserOnce
        hasCenteredOnUserOnce = true
        _uiState.update { state ->
            state.copy(
                userLocation = location,
                cameraCommand = if (shouldCenter) {
                    CameraCommand(location.lat, location.lon, 14.0)
                } else {
                    state.cameraCommand
                }
            )
        }
        if (shouldCenter) {
            loadAroundAnchor(location, radiusKm = currentEffectiveRadius(), zoom = 14)
        } else {
            recomputeStationLists()
        }
    }

    fun recenterOnUserLocation() {
        val target = _uiState.value.userLocation ?: FueloUiState.DEFAULT_ANCHOR
        _uiState.update {
            it.copy(
                selectedCity = if (it.listMode == ListMode.CITY) it.selectedCity else null,
                cameraCommand = CameraCommand(target.lat, target.lon, 14.5)
            )
        }
        loadAroundAnchor(target, radiusKm = currentEffectiveRadius(), zoom = 14)
    }

    fun onMapViewportChanged(bounds: GeoBounds, zoom: Int, isUserGesture: Boolean) {
        lastViewportBounds = bounds
        lastViewportZoom = zoom

        // Option A (live auto-sync): manual panning/zooming switches scope to Map View
        // so the sidebar strictly mirrors what is inside the viewfinder.
        if (isUserGesture && _uiState.value.listMode != ListMode.MAP_VIEW) {
            _uiState.update {
                it.copy(
                    listMode = ListMode.MAP_VIEW,
                    listResetNonce = System.nanoTime()
                )
            }
        }

        mapFetchJob?.cancel()
        mapFetchJob = viewModelScope.launch {
            delay(320L)
            fetchViewportStations(bounds, zoom)
        }
    }

    fun onSortOrderSelected(sortOrder: SortOrder) {
        if (sortOrder == _uiState.value.sortOrder) return
        _uiState.update {
            it.copy(
                sortOrder = sortOrder,
                listResetNonce = System.nanoTime()
            )
        }
        recomputeStationLists()
    }

    fun onFuelSelected(fuel: FuelType) {
        if (fuel == _uiState.value.selectedFuel) return
        priceEnrichJob?.cancel()
        singleDetailJob?.cancel()
        detailMap.clear()
        _uiState.update {
            it.copy(
                selectedFuel = fuel,
                selectedStation = it.selectedStation?.copy(
                    price = null,
                    fuelLabel = null,
                    isLoadingPrice = true
                )
            )
        }
        refreshCurrentMode()
        _uiState.value.selectedStation?.let { loadSingleStationDetail(it.id) }
    }

    fun onModeSelected(mode: ListMode) {
        if (mode == _uiState.value.listMode) return
        _uiState.update { state ->
            val city = if (mode == ListMode.CITY && state.selectedCity == null) {
                DEFAULT_BULGARIAN_CITIES.first()
            } else {
                state.selectedCity
            }
            state.copy(
                listMode = mode,
                selectedCity = city,
                selectedStation = null
            )
        }
        if (mode == ListMode.CITY) {
            _uiState.value.selectedCity?.let { jumpToCity(it) }
        } else if (mode == ListMode.NEARBY) {
            val anchor = _uiState.value.userLocation ?: FueloUiState.DEFAULT_ANCHOR
            _uiState.update {
                it.copy(cameraCommand = CameraCommand(anchor.lat, anchor.lon, 13.5))
            }
            loadAroundAnchor(anchor, radiusKm = 5.0, zoom = 16)
        } else if (mode == ListMode.RADIUS) {
            val anchor = _uiState.value.userLocation ?: FueloUiState.DEFAULT_ANCHOR
            val r = _uiState.value.radiusKm
            _uiState.update {
                it.copy(cameraCommand = CameraCommand(anchor.lat, anchor.lon, zoomForRadius(r)))
            }
            loadAroundAnchor(anchor, radiusKm = r, zoom = 16)
        } else {
            refreshCurrentMode()
        }
    }

    fun onRadiusSelected(radiusKm: Double) {
        if (radiusKm == _uiState.value.radiusKm) return
        _uiState.update { it.copy(radiusKm = radiusKm) }
        val anchor = _uiState.value.anchorPoint
        val zoom = zoomForRadius(radiusKm)
        _uiState.update {
            it.copy(cameraCommand = CameraCommand(anchor.lat, anchor.lon, zoom))
        }
        loadAroundAnchor(anchor, radiusKm = radiusKm, zoom = 16)
    }

    fun onSearchActiveChanged(active: Boolean) {
        _uiState.update { it.copy(isSearchActive = active) }
    }

    fun onCityQueryChanged(query: String) {
        _uiState.update { it.copy(cityQuery = query) }
        citySearchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(citySearchResults = emptyList(), isSearchingCity = false) }
            return
        }
        citySearchJob = viewModelScope.launch {
            delay(350L)
            _uiState.update { it.copy(isSearchingCity = true) }
            val result = geocoder.searchCity(query)
            _uiState.update { state ->
                state.copy(
                    isSearchingCity = false,
                    citySearchResults = result.getOrDefault(emptyList())
                )
            }
        }
    }

    fun jumpToCity(city: CityOption) {
        _uiState.update {
            it.copy(
                listMode = ListMode.CITY,
                selectedCity = city,
                cityQuery = city.name,
                isSearchActive = false,
                selectedStation = null,
                cameraCommand = CameraCommand(city.lat, city.lon, zoomForRadius(city.radiusKm))
            )
        }
        loadAroundAnchor(GeoPointData(city.lat, city.lon), radiusKm = city.radiusKm, zoom = 16)
    }

    fun onStationClicked(station: MapStation) {
        if (station.isCluster) {
            val targetZoom = (lastViewportZoom + 2).coerceAtMost(17).toDouble()
            _uiState.update {
                it.copy(cameraCommand = CameraCommand(station.lat, station.lon, targetZoom))
            }
            return
        }

        val enriched = mergeWithDetails(station, _uiState.value.anchorPoint)
        _uiState.update {
            it.copy(
                selectedStation = enriched.copy(isLoadingPrice = enriched.price == null),
                selectedStationAllPrices = emptyList(),
                isLoadingAllPrices = true,
                cameraCommand = CameraCommand(station.lat, station.lon, maxOf(lastViewportZoom.toDouble(), 15.0))
            )
        }
        if (enriched.price == null || enriched.name == null) {
            loadSingleStationDetail(station.id)
        }
        loadAllPricesForSelectedStation(station.id)
    }

    fun clearSelectedStation() {
        allPricesJob?.cancel()
        _uiState.update {
            it.copy(
                selectedStation = null,
                selectedStationAllPrices = emptyList(),
                isLoadingAllPrices = false
            )
        }
    }

    private fun loadAllPricesForSelectedStation(stationId: Int) {
        allPricesJob?.cancel()
        allPricesJob = viewModelScope.launch {
            val allPrices = repository.fetchAllFuelPricesForStation(stationId)
            _uiState.update { state ->
                if (state.selectedStation?.id == stationId) {
                    state.copy(
                        selectedStationAllPrices = allPrices,
                        isLoadingAllPrices = false
                    )
                } else {
                    state
                }
            }
        }
    }

    fun forceRefresh() {
        repository.clearCaches()
        detailMap.clear()
        refreshCurrentMode()
        _uiState.value.selectedStation?.let {
            loadSingleStationDetail(it.id)
            loadAllPricesForSelectedStation(it.id)
        }
    }

    fun refreshCurrentMode() {
        val state = _uiState.value
        when (state.listMode) {
            ListMode.MAP_VIEW -> {
                val bounds = lastViewportBounds
                if (bounds != null) {
                    mapFetchJob?.cancel()
                    mapFetchJob = viewModelScope.launch {
                        fetchViewportStations(bounds, lastViewportZoom)
                    }
                } else {
                    loadAroundAnchor(state.anchorPoint, radiusKm = 5.0, zoom = 15)
                }
            }
            ListMode.NEARBY -> {
                val anchor = state.userLocation ?: FueloUiState.DEFAULT_ANCHOR
                loadAroundAnchor(anchor, radiusKm = 5.0, zoom = 16)
            }
            ListMode.RADIUS -> {
                val anchor = state.userLocation ?: FueloUiState.DEFAULT_ANCHOR
                loadAroundAnchor(anchor, radiusKm = state.radiusKm, zoom = 16)
            }
            ListMode.CITY -> {
                val city = state.selectedCity ?: DEFAULT_BULGARIAN_CITIES.first()
                loadAroundAnchor(GeoPointData(city.lat, city.lon), radiusKm = city.radiusKm, zoom = 16)
            }
        }
    }

    private fun currentEffectiveRadius(): Double {
        return when (_uiState.value.listMode) {
            ListMode.MAP_VIEW -> 5.0
            ListMode.NEARBY -> 5.0
            ListMode.RADIUS -> _uiState.value.radiusKm
            ListMode.CITY -> _uiState.value.selectedCity?.radiusKm ?: 12.0
        }
    }

    private fun zoomForRadius(radiusKm: Double): Double = when {
        radiusKm <= 2.5 -> 14.5
        radiusKm <= 6.0 -> 13.2
        radiusKm <= 12.0 -> 12.2
        radiusKm <= 25.0 -> 11.0
        else -> 10.0
    }

    private suspend fun fetchViewportStations(bounds: GeoBounds, zoom: Int) {
        _uiState.update { it.copy(isLoadingMap = true, errorMessage = null, listResetNonce = System.nanoTime()) }
        val fuel = _uiState.value.selectedFuel
        val result = repository.fetchStationsInBounds(bounds, fuel, zoom)
        result.onSuccess { stations ->
            rawMapStations = stations
            _uiState.update { it.copy(isLoadingMap = false) }
            recomputeStationLists()
            enrichPricesForCurrentList()
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isLoadingMap = false,
                    errorMessage = err.message ?: "Failed to load stations"
                )
            }
        }
    }

    private fun loadAroundAnchor(anchor: GeoPointData, radiusKm: Double, zoom: Int) {
        mapFetchJob?.cancel()
        mapFetchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMap = true, errorMessage = null, listResetNonce = System.nanoTime()) }
            val bounds = boundsAroundPoint(anchor.lat, anchor.lon, radiusKm)
            val fuel = _uiState.value.selectedFuel
            val result = repository.fetchStationsInBounds(bounds, fuel, zoom)
            result.onSuccess { stations ->
                val individuals = stations.filter { !it.isCluster }
                rawRadiusStations = individuals
                if (rawMapStations.isEmpty() || _uiState.value.listMode != ListMode.NEARBY) {
                    rawMapStations = stations
                }
                _uiState.update { it.copy(isLoadingMap = false) }
                recomputeStationLists()
                enrichPricesForCurrentList()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingMap = false,
                        errorMessage = err.message ?: "Failed to load stations"
                    )
                }
            }
        }
    }

    private fun loadSingleStationDetail(stationId: Int) {
        val fuel = _uiState.value.selectedFuel
        singleDetailJob?.cancel()
        singleDetailJob = viewModelScope.launch {
            val res = repository.fetchStationDetail(stationId, fuel)
            if (_uiState.value.selectedFuel != fuel) return@launch
            res.onSuccess { detail ->
                detailMap[stationId] = detail
                recomputeStationLists()
            }.onFailure {
                _uiState.update { state ->
                    if (state.selectedStation?.id == stationId) {
                        state.copy(selectedStation = state.selectedStation.copy(isLoadingPrice = false))
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun enrichPricesForCurrentList() {
        priceEnrichJob?.cancel()
        val fuel = _uiState.value.selectedFuel

        // Prioritize individual stations currently visible on the map (closest to viewport center),
        // then any remaining stations in the active list so panning anywhere loads map price pills.
        val viewportCenter = lastViewportBounds?.let { b ->
            GeoPointData((b.latMin + b.latMax) / 2.0, (b.lonMin + b.lonMax) / 2.0)
        } ?: _uiState.value.anchorPoint

        val visibleMapStations = _uiState.value.mapStations
            .asSequence()
            .filter { !it.isCluster }
            .sortedBy { haversineKm(viewportCenter.lat, viewportCenter.lon, it.lat, it.lon) }

        val targets = (visibleMapStations + _uiState.value.listStations.asSequence().filter { !it.isCluster })
            .distinctBy { it.id }
            .take(MAX_PRICE_ENRICH_COUNT)
            .toList()

        if (targets.isEmpty()) {
            _uiState.update { it.copy(pricesLoadedCount = 0, pricesTotalCount = 0) }
            return
        }

        val alreadyLoaded = targets.count { detailMap.containsKey(it.id) || repository.getCachedDetail(it.id, fuel) != null }
        val toFetch = targets.filter { !detailMap.containsKey(it.id) }

        _uiState.update {
            it.copy(pricesLoadedCount = alreadyLoaded, pricesTotalCount = targets.size)
        }

        if (toFetch.isEmpty()) return

        priceEnrichJob = viewModelScope.launch {
            val semaphore = Semaphore(4)
            var loaded = alreadyLoaded
            coroutineScope {
                toFetch.map { station ->
                    async {
                        semaphore.withPermit {
                            val res = repository.fetchStationDetail(station.id, fuel)
                            if (_uiState.value.selectedFuel != fuel) return@withPermit
                            res.onSuccess { detail ->
                                detailMap[station.id] = detail
                            }
                            loaded++
                            _uiState.update { it.copy(pricesLoadedCount = loaded.coerceAtMost(targets.size)) }
                            recomputeStationLists()
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun mergeWithDetails(station: MapStation, anchor: GeoPointData): MapStation {
        val fuel = _uiState.value.selectedFuel
        val detail = detailMap[station.id] ?: repository.getCachedDetail(station.id, fuel)
        val dist = haversineKm(anchor.lat, anchor.lon, station.lat, station.lon)
        return station.copy(
            name = detail?.name ?: station.name,
            address = detail?.address ?: station.address,
            city = detail?.city ?: station.city,
            fuelLabel = detail?.fuelLabel ?: station.fuelLabel,
            price = detail?.price ?: station.price,
            currency = detail?.currency ?: station.currency,
            detailUrl = detail?.detailUrl ?: station.detailUrl,
            distanceKm = dist,
            isLoadingPrice = false
        )
    }

    private fun recomputeStationLists() {
        val state = _uiState.value
        val anchor = state.anchorPoint

        val mergedMap = rawMapStations.map { s ->
            if (s.isCluster) s else mergeWithDetails(s, anchor)
        }

        val rawForScope = when (state.listMode) {
            ListMode.MAP_VIEW -> {
                val bounds = lastViewportBounds
                rawMapStations
                    .filter { !it.isCluster }
                    .filter { bounds == null || bounds.contains(it.lat, it.lon) }
                    .distinctBy { it.id }
                    .map { mergeWithDetails(it, anchor) }
            }
            ListMode.NEARBY -> {
                val gps = state.userLocation ?: FueloUiState.DEFAULT_ANCHOR
                (rawRadiusStations + rawMapStations)
                    .filter { !it.isCluster }
                    .distinctBy { it.id }
                    .map { mergeWithDetails(it, gps) }
                    .filter { (it.distanceKm ?: Double.MAX_VALUE) <= 5.5 }
            }
            ListMode.RADIUS -> {
                val gps = state.userLocation ?: FueloUiState.DEFAULT_ANCHOR
                (rawRadiusStations + rawMapStations)
                    .filter { !it.isCluster }
                    .distinctBy { it.id }
                    .map { mergeWithDetails(it, gps) }
                    .filter { (it.distanceKm ?: Double.MAX_VALUE) <= state.radiusKm }
            }
            ListMode.CITY -> {
                val cityRadius = state.selectedCity?.radiusKm ?: 12.0
                (rawRadiusStations + rawMapStations)
                    .filter { !it.isCluster }
                    .distinctBy { it.id }
                    .map { mergeWithDetails(it, anchor) }
                    .filter { (it.distanceKm ?: Double.MAX_VALUE) <= cityRadius }
            }
        }

        val sourceForList = when (state.sortOrder) {
            SortOrder.CHEAPEST -> rawForScope.sortedWith(
                compareBy<MapStation> { it.price == null }
                    .thenBy { it.price ?: Double.MAX_VALUE }
                    .thenBy { it.distanceKm ?: Double.MAX_VALUE }
            )
            SortOrder.CLOSEST -> rawForScope.sortedBy { it.distanceKm ?: Double.MAX_VALUE }
        }

        val onlyClustersInView = state.listMode == ListMode.MAP_VIEW &&
            sourceForList.isEmpty() &&
            rawMapStations.any { it.isCluster }

        val cheapestId = sourceForList
            .filter { it.price != null }
            .minByOrNull { it.price!! }
            ?.id

        val updatedSelected = state.selectedStation?.let { sel ->
            sourceForList.find { it.id == sel.id }
                ?: mergedMap.find { it.id == sel.id }
                ?: mergeWithDetails(sel, anchor)
        }

        _uiState.update {
            it.copy(
                mapStations = mergedMap,
                listStations = sourceForList,
                hasOnlyClustersInView = onlyClustersInView,
                cheapestStationId = cheapestId,
                selectedStation = updatedSelected
            )
        }
    }

    companion object {
        private const val MAX_PRICE_ENRICH_COUNT = 36
    }
}
