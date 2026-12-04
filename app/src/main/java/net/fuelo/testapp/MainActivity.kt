package net.fuelo.testapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import net.fuelo.testapp.data.LocationHelper
import net.fuelo.testapp.ui.FueloViewModel
import net.fuelo.testapp.ui.components.FueloAppScreen
import net.fuelo.testapp.ui.theme.FueloTheme

class MainActivity : ComponentActivity() {

    private lateinit var locationHelper: LocationHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locationHelper = LocationHelper(this)

        val prefs = getSharedPreferences("fuelo_prefs", Context.MODE_PRIVATE)

        setContent {
            var isDarkMap by remember { mutableStateOf(prefs.getBoolean("dark_map", true)) }

            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDarkMap
                controller.isAppearanceLightNavigationBars = !isDarkMap
            }

            FueloTheme(darkTheme = isDarkMap, dynamicColor = true) {
                val vm: FueloViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()

                BackHandler(enabled = uiState.isSearchActive || uiState.selectedStation != null) {
                    when {
                        uiState.isSearchActive -> vm.onSearchActiveChanged(false)
                        uiState.selectedStation != null -> vm.clearSelectedStation()
                    }
                }

                var foldingFeature by remember { mutableStateOf<FoldingFeature?>(null) }

                // Observe foldable hinge posture in real time
                LaunchedEffect(this@MainActivity) {
                    WindowInfoTracker.getOrCreate(this@MainActivity)
                        .windowLayoutInfo(this@MainActivity)
                        .collect { layoutInfo ->
                            foldingFeature = layoutInfo.displayFeatures
                                .filterIsInstance<FoldingFeature>()
                                .firstOrNull()
                        }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    vm.onLocationPermissionResult(granted)
                    if (granted) {
                        locationHelper.getLastKnownLocation()?.let { vm.onUserLocationUpdated(it) }
                        locationHelper.startUpdates { vm.onUserLocationUpdated(it) }
                    }
                }

                LaunchedEffect(Unit) {
                    val hasFine = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                    if (hasFine || hasCoarse) {
                        vm.onLocationPermissionResult(true)
                        locationHelper.getLastKnownLocation()?.let { vm.onUserLocationUpdated(it) }
                        locationHelper.startUpdates { vm.onUserLocationUpdated(it) }
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }

                DisposableEffect(Unit) {
                    onDispose { locationHelper.stopUpdates() }
                }

                FueloAppScreen(
                    uiState = uiState,
                    foldingFeature = foldingFeature,
                    isDarkMap = isDarkMap,
                    onToggleDarkMap = {
                        isDarkMap = !isDarkMap
                        prefs.edit().putBoolean("dark_map", isDarkMap).apply()
                    },
                    onViewportChanged = vm::onMapViewportChanged,
                    onStationClick = vm::onStationClicked,
                    onClearSelectedStation = vm::clearSelectedStation,
                    onFuelSelected = vm::onFuelSelected,
                    onModeSelected = vm::onModeSelected,
                    onSortOrderSelected = vm::onSortOrderSelected,
                    onRadiusSelected = vm::onRadiusSelected,
                    onCityQueryChanged = vm::onCityQueryChanged,
                    onSearchActiveChanged = vm::onSearchActiveChanged,
                    onCitySelected = vm::jumpToCity,
                    onRecenterClick = {
                        if (uiState.hasLocationPermission) {
                            locationHelper.getLastKnownLocation()?.let { vm.onUserLocationUpdated(it) }
                            vm.recenterOnUserLocation()
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onRefreshClick = vm::forceRefresh
                )
            }
        }
    }
}
