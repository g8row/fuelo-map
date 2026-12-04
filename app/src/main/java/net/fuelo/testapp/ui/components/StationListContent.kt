package net.fuelo.testapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.fuelo.testapp.model.CityOption
import net.fuelo.testapp.model.DEFAULT_BULGARIAN_CITIES
import net.fuelo.testapp.model.ListMode
import net.fuelo.testapp.model.MapStation
import net.fuelo.testapp.model.SortOrder
import net.fuelo.testapp.ui.FueloUiState
import net.fuelo.testapp.ui.map.MarkerIconFactory
import java.util.Locale

private val RADIUS_OPTIONS = listOf(2.0, 5.0, 10.0, 25.0, 50.0)

@Composable
fun StationListContent(
    uiState: FueloUiState,
    onModeSelected: (ListMode) -> Unit,
    onSortOrderSelected: (SortOrder) -> Unit,
    onRadiusSelected: (Double) -> Unit,
    onCitySelected: (CityOption) -> Unit,
    onStationClick: (MapStation) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Header summary row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val title = when (uiState.listMode) {
                    ListMode.MAP_VIEW -> "Stations in map view"
                    ListMode.NEARBY -> "Nearby stations (5 km)"
                    ListMode.RADIUS -> "Stations within ${uiState.radiusKm.toInt()} km"
                    ListMode.CITY -> "Stations in ${uiState.selectedCity?.name ?: "City"}"
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${uiState.selectedFuel.fullLabel} • ${uiState.listStations.size} stations",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val cheapest = uiState.listStations.find { it.id == uiState.cheapestStationId }
                if (cheapest?.formattedPrice != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Best ${cheapest.formattedPrice}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Compact Sort toggle pill (Cheapest / Closest)
                val nextSort = if (uiState.sortOrder == SortOrder.CHEAPEST) SortOrder.CLOSEST else SortOrder.CHEAPEST
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { onSortOrderSelected(nextSort) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort order",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = uiState.sortOrder.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scope switcher pills (In View / Nearby / In Radius / City)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ListMode.entries) { mode ->
                val selected = mode == uiState.listMode
                val icon = when (mode) {
                    ListMode.MAP_VIEW -> Icons.Rounded.Map
                    ListMode.NEARBY -> Icons.Rounded.NearMe
                    ListMode.RADIUS -> Icons.Rounded.Radar
                    ListMode.CITY -> Icons.Rounded.LocationCity
                }
                FilterChip(
                    selected = selected,
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.label, fontWeight = FontWeight.Medium) },
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        // Radius selector when in RADIUS mode
        if (uiState.listMode == ListMode.RADIUS) {
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(RADIUS_OPTIONS) { radius ->
                    val selected = radius == uiState.radiusKm
                    FilterChip(
                        selected = selected,
                        onClick = { onRadiusSelected(radius) },
                        label = { Text("${radius.toInt()} km") },
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }
        }

        // Quick city presets when in CITY mode
        if (uiState.listMode == ListMode.CITY) {
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DEFAULT_BULGARIAN_CITIES) { city ->
                    val selected = uiState.selectedCity?.name == city.name
                    FilterChip(
                        selected = selected,
                        onClick = { onCitySelected(city) },
                        label = { Text(city.name) },
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }
        }

        // Live loading indicator while prices stream in
        val isStreamingPrices =
            uiState.pricesTotalCount > 0 && uiState.pricesLoadedCount < uiState.pricesTotalCount
        if (uiState.isLoadingMap || isStreamingPrices) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (uiState.isLoadingMap) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    val progress = uiState.pricesLoadedCount.toFloat() / uiState.pricesTotalCount.coerceAtLeast(1)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Fetching live prices (${uiState.pricesLoadedCount}/${uiState.pricesTotalCount})...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }

        if (uiState.errorMessage != null) {
            Text(
                text = uiState.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        if (uiState.listStations.isEmpty() && !uiState.isLoadingMap) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (uiState.hasOnlyClustersInView) {
                        "Zoom in on the map (or tap a cluster) to list individual stations in this area."
                    } else {
                        "No stations in this view. Pan or zoom out, or pick a city/radius."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            key(
                uiState.listMode,
                uiState.sortOrder,
                uiState.selectedFuel,
                uiState.radiusKm,
                uiState.selectedCity?.name,
                uiState.listResetNonce
            ) {
                val listState = rememberLazyListState()
                var userHasScrolled by remember { mutableStateOf(false) }

                LaunchedEffect(listState.isScrollInProgress, listState.firstVisibleItemIndex) {
                    if (listState.isScrollInProgress && listState.firstVisibleItemIndex > 0) {
                        userHasScrolled = true
                    } else if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                        userHasScrolled = false
                    }
                }

                // Prevent Compose key-anchoring from jumping down when streaming prices re-sort the list
                val orderSignature = uiState.listStations.take(5).map { it.id }
                LaunchedEffect(orderSignature) {
                    if (!userHasScrolled) {
                        listState.scrollToItem(0)
                    }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(uiState.listStations, key = { it.id }) { station ->
                        StationRowItem(
                            station = station,
                            isCheapest = station.id == uiState.cheapestStationId,
                            onClick = { onStationClick(station) }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = 72.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StationRowItem(
    station: MapStation,
    isCheapest: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Real brand logo avatar (falls back to colored badge)
        BrandLogoAvatar(
            logo = station.logo,
            size = 44.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = station.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCheapest) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "CHEAPEST",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            val subtitle = buildString {
                station.distanceKm?.let { d ->
                    append(String.format(Locale.US, "%.1f km", d))
                }
                if (!station.address.isNullOrBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(station.address)
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            val priceText = station.formattedPrice
            if (priceText != null) {
                Text(
                    text = priceText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCheapest) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                )
                station.fuelLabel?.let { lbl ->
                    Text(
                        text = lbl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.LocalGasStation,
                    contentDescription = "Loading price",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Tap",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
