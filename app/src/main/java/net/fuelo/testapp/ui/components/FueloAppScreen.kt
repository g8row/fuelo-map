package net.fuelo.testapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.window.layout.FoldingFeature
import net.fuelo.testapp.model.CityOption
import net.fuelo.testapp.model.FuelType
import net.fuelo.testapp.model.GeoBounds
import net.fuelo.testapp.model.ListMode
import net.fuelo.testapp.model.MapStation
import net.fuelo.testapp.model.SortOrder
import net.fuelo.testapp.ui.FueloUiState
import net.fuelo.testapp.ui.map.OsmMapView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FueloAppScreen(
    uiState: FueloUiState,
    foldingFeature: FoldingFeature?,
    isDarkMap: Boolean,
    onToggleDarkMap: () -> Unit,
    onViewportChanged: (GeoBounds, Int, Boolean) -> Unit,
    onStationClick: (MapStation) -> Unit,
    onClearSelectedStation: () -> Unit,
    onFuelSelected: (FuelType) -> Unit,
    onModeSelected: (ListMode) -> Unit,
    onSortOrderSelected: (SortOrder) -> Unit,
    onRadiusSelected: (Double) -> Unit,
    onCityQueryChanged: (String) -> Unit,
    onSearchActiveChanged: (Boolean) -> Unit,
    onCitySelected: (CityOption) -> Unit,
    onRecenterClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthDp = configuration.screenWidthDp

    val isBookModeFold = foldingFeature != null &&
        foldingFeature.orientation == FoldingFeature.Orientation.VERTICAL &&
        foldingFeature.isSeparating

    val isTabletopFold = foldingFeature != null &&
        foldingFeature.orientation == FoldingFeature.Orientation.HORIZONTAL &&
        foldingFeature.state == FoldingFeature.State.HALF_OPENED

    val useSideBySide = isBookModeFold || screenWidthDp >= 600

    // Keep the MapLibre MapView alive across fold/unfold posture changes via movableContentOf
    val latestUiState = rememberUpdatedState(uiState)
    val latestIsDarkMap = rememberUpdatedState(isDarkMap)
    val latestOnViewportChanged = rememberUpdatedState(onViewportChanged)
    val latestOnStationClick = rememberUpdatedState(onStationClick)

    val sharedMap = remember {
        movableContentOf {
            OsmMapView(
                stations = latestUiState.value.mapStations,
                selectedStationId = latestUiState.value.selectedStation?.id,
                cheapestStationId = latestUiState.value.cheapestStationId,
                userLocation = latestUiState.value.userLocation,
                cameraCommand = latestUiState.value.cameraCommand,
                isDarkMap = latestIsDarkMap.value,
                onViewportChanged = { bounds, zoom, userGesture ->
                    latestOnViewportChanged.value(bounds, zoom, userGesture)
                },
                onStationClick = { station -> latestOnStationClick.value(station) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    when {
        isTabletopFold -> {
            // Tabletop foldable posture: Map on top half, station sheet on bottom half
            val foldTopDp = with(density) { foldingFeature!!.bounds.top.toDp() }
            val foldHeightDp = with(density) { foldingFeature.bounds.height().toDp() }

            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(foldTopDp.coerceAtLeast(200.dp))
                ) {
                    MapWithFloatingControls(
                        uiState = uiState,
                        isDarkMap = isDarkMap,
                        onToggleDarkMap = onToggleDarkMap,
                        showTopSearch = true,
                        fabBottomPadding = 16.dp,
                        mapContent = sharedMap,
                        onFuelSelected = onFuelSelected,
                        onCityQueryChanged = onCityQueryChanged,
                        onSearchActiveChanged = onSearchActiveChanged,
                        onCitySelected = onCitySelected,
                        onRecenterClick = onRecenterClick,
                        onRefreshClick = onRefreshClick
                    )
                }

                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(foldHeightDp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    SheetBodyContent(
                        uiState = uiState,
                        onModeSelected = onModeSelected,
                        onSortOrderSelected = onSortOrderSelected,
                        onRadiusSelected = onRadiusSelected,
                        onCitySelected = onCitySelected,
                        onStationClick = onStationClick,
                        onClearSelectedStation = onClearSelectedStation
                    )
                }
            }
        }

        useSideBySide -> {
            // Unfolded foldable / tablet / landscape: Google Maps two-pane layout
            val leftPaneWidth = if (isBookModeFold) {
                with(density) { foldingFeature!!.bounds.left.toDp() }.coerceIn(300.dp, 420.dp)
            } else {
                (screenWidthDp * 0.42f).dp.coerceIn(300.dp, 380.dp)
            }
            val hingeGap = if (isBookModeFold) {
                with(density) { foldingFeature!!.bounds.width().toDp() }
            } else {
                0.dp
            }

            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .width(leftPaneWidth)
                        .fillMaxHeight()
                        .zIndex(2f)
                        .clipToBounds(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(top = 10.dp)
                    ) {
                        TopSearchAndFilters(
                            cityQuery = uiState.cityQuery,
                            isSearchActive = uiState.isSearchActive,
                            isSearchingCity = uiState.isSearchingCity,
                            citySearchResults = uiState.citySearchResults,
                            selectedFuel = uiState.selectedFuel,
                            onCityQueryChanged = onCityQueryChanged,
                            onSearchActiveChanged = onSearchActiveChanged,
                            onCitySelected = onCitySelected,
                            onFuelSelected = onFuelSelected
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SheetBodyContent(
                            uiState = uiState,
                            onModeSelected = onModeSelected,
                            onSortOrderSelected = onSortOrderSelected,
                            onRadiusSelected = onRadiusSelected,
                            onCitySelected = onCitySelected,
                            onStationClick = onStationClick,
                            onClearSelectedStation = onClearSelectedStation,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (hingeGap > 0.dp) {
                    Spacer(
                        modifier = Modifier
                            .width(hingeGap)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                ) {
                    MapWithFloatingControls(
                        uiState = uiState,
                        isDarkMap = isDarkMap,
                        onToggleDarkMap = onToggleDarkMap,
                        showTopSearch = false,
                        fabBottomPadding = 24.dp,
                        mapContent = sharedMap,
                        onFuelSelected = onFuelSelected,
                        onCityQueryChanged = onCityQueryChanged,
                        onSearchActiveChanged = onSearchActiveChanged,
                        onCitySelected = onCitySelected,
                        onRecenterClick = onRecenterClick,
                        onRefreshClick = onRefreshClick
                    )
                }
            }
        }

        else -> {
            // Standard phone / folded cover screen: Google Maps draggable bottom sheet
            val sheetState = rememberStandardBottomSheetState(
                initialValue = SheetValue.PartiallyExpanded,
                skipHiddenState = true
            )
            val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)

            // Expand sheet slightly when a station is tapped on the map
            LaunchedEffect(uiState.selectedStation?.id) {
                if (uiState.selectedStation != null) {
                    runCatching { sheetState.expand() }
                }
            }

            BottomSheetScaffold(
                scaffoldState = scaffoldState,
                sheetPeekHeight = 190.dp,
                sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                sheetContainerColor = MaterialTheme.colorScheme.surface,
                sheetShadowElevation = 12.dp,
                sheetContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .height((configuration.screenHeightDp * 0.62f).dp)
                    ) {
                        SheetBodyContent(
                            uiState = uiState,
                            onModeSelected = onModeSelected,
                            onSortOrderSelected = onSortOrderSelected,
                            onRadiusSelected = onRadiusSelected,
                            onCitySelected = onCitySelected,
                            onStationClick = onStationClick,
                            onClearSelectedStation = onClearSelectedStation
                        )
                    }
                }
            ) {
                MapWithFloatingControls(
                    uiState = uiState,
                    isDarkMap = isDarkMap,
                    onToggleDarkMap = onToggleDarkMap,
                    showTopSearch = true,
                    fabBottomPadding = 206.dp,
                    mapContent = sharedMap,
                    onFuelSelected = onFuelSelected,
                    onCityQueryChanged = onCityQueryChanged,
                    onSearchActiveChanged = onSearchActiveChanged,
                    onCitySelected = onCitySelected,
                    onRecenterClick = onRecenterClick,
                    onRefreshClick = onRefreshClick
                )
            }
        }
    }
}

@Composable
private fun MapWithFloatingControls(
    uiState: FueloUiState,
    isDarkMap: Boolean,
    onToggleDarkMap: () -> Unit,
    showTopSearch: Boolean,
    fabBottomPadding: androidx.compose.ui.unit.Dp,
    mapContent: @Composable () -> Unit,
    onFuelSelected: (FuelType) -> Unit,
    onCityQueryChanged: (String) -> Unit,
    onSearchActiveChanged: (Boolean) -> Unit,
    onCitySelected: (CityOption) -> Unit,
    onRecenterClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        mapContent()

        // Subtle OSM / OpenFreeMap attribution (ODbL compliant)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 10.dp, bottom = fabBottomPadding),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        ) {
            Text(
                text = "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        if (showTopSearch) {
            TopSearchAndFilters(
                cityQuery = uiState.cityQuery,
                isSearchActive = uiState.isSearchActive,
                isSearchingCity = uiState.isSearchingCity,
                citySearchResults = uiState.citySearchResults,
                selectedFuel = uiState.selectedFuel,
                onCityQueryChanged = onCityQueryChanged,
                onSearchActiveChanged = onSearchActiveChanged,
                onCitySelected = onCitySelected,
                onFuelSelected = onFuelSelected,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 10.dp)
            )
        }

        // Google Maps style floating action buttons on bottom-right above sheet
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 14.dp, bottom = fabBottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = onToggleDarkMap,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                elevation = FloatingActionButtonDefaults.elevation(4.dp)
            ) {
                Icon(
                    imageVector = if (isDarkMap) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Toggle map theme",
                    modifier = Modifier.size(20.dp)
                )
            }

            SmallFloatingActionButton(
                onClick = onRefreshClick,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                elevation = FloatingActionButtonDefaults.elevation(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh stations",
                    modifier = Modifier.size(20.dp)
                )
            }

            FloatingActionButton(
                onClick = onRecenterClick,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                elevation = FloatingActionButtonDefaults.elevation(6.dp),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "My location"
                )
            }
        }
    }
}

@Composable
private fun SheetBodyContent(
    uiState: FueloUiState,
    onModeSelected: (ListMode) -> Unit,
    onSortOrderSelected: (SortOrder) -> Unit,
    onRadiusSelected: (Double) -> Unit,
    onCitySelected: (CityOption) -> Unit,
    onStationClick: (MapStation) -> Unit,
    onClearSelectedStation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = uiState.selectedStation
    if (selected != null) {
        StationDetailContent(
            station = selected,
            selectedFuel = uiState.selectedFuel,
            allFuelPrices = uiState.selectedStationAllPrices,
            isLoadingAllPrices = uiState.isLoadingAllPrices,
            isCheapest = selected.id == uiState.cheapestStationId,
            onBack = onClearSelectedStation,
            modifier = modifier
        )
    } else {
        StationListContent(
            uiState = uiState,
            onModeSelected = onModeSelected,
            onSortOrderSelected = onSortOrderSelected,
            onRadiusSelected = onRadiusSelected,
            onCitySelected = onCitySelected,
            onStationClick = onStationClick,
            modifier = modifier
        )
    }
}
