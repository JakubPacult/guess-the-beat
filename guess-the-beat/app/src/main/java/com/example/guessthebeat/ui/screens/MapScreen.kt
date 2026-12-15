package com.example.guessthebeat.ui.screens

import android.Manifest
import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.StatsRepository
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.data.firebase.FriendsRepository
import com.example.guessthebeat.location.LocationHelper
import com.example.guessthebeat.location.UserLocationData
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

private val OpenStreetMapFrTileSource = XYTileSource(
    "OpenStreetMap_FR",
    0,
    19,
    256,
    ".png",
    arrayOf(
        "https://a.tile.openstreetmap.fr/osmfr/",
        "https://b.tile.openstreetmap.fr/osmfr/",
        "https://c.tile.openstreetmap.fr/osmfr/"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    currentUserId: String?,
    userProfile: UserProfile?,
    stats: PlayerStats?,
    onRefreshStats: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locationHelper = remember(context) { LocationHelper(context) }
    val statsRepository = remember { StatsRepository() }
    val friendsRepository = remember { FriendsRepository() }

    var hasPermission by remember { mutableStateOf(locationHelper.hasLocationPermission()) }
    var currentLocation by remember { mutableStateOf<UserLocationData?>(null) }
    var friendsStats by remember { mutableStateOf<List<PlayerStats>>(emptyList()) }
    var showFriendsOnMap by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Ładowanie statystyk znajomych
    LaunchedEffect(currentUserId) {
        val uid = currentUserId
        if (uid != null) {
            val acceptedUids = friendsRepository.getAcceptedFriendUids(uid)
            friendsStats = friendsRepository.getUsersStats(acceptedUids)
        } else {
            friendsStats = emptyList()
        }
    }

    // Launcher do prośby o uprawnienia lokalizacyjne
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val isGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasPermission = isGranted
        if (isGranted) {
            scope.launch {
                isLocating = true
                currentLocation = locationHelper.getCurrentLocation()
                isLocating = false
            }
        }
    }

    // Inicjalizacja osmdroid configuration
    LaunchedEffect(Unit) {
        val sharedPrefs = context.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
        Configuration.getInstance().load(context, sharedPrefs)
        Configuration.getInstance().userAgentValue = "Mozilla/5.0 (Android Mobile App; GuessTheBeat/1.21)"

        if (hasPermission) {
            isLocating = true
            currentLocation = locationHelper.getCurrentLocation()
            isLocating = false
        }
    }

    val hasRecordedLocation = stats?.highScoreLat != null && stats?.highScoreLng != null
    val targetLat = stats?.highScoreLat ?: currentLocation?.latitude ?: 52.2297 // Domyślnie Polska/Warszawa
    val targetLng = stats?.highScoreLng ?: currentLocation?.longitude ?: 21.0122

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Widok Mapy OpenStreetMap
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val sharedPrefs = ctx.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
                Configuration.getInstance().load(ctx, sharedPrefs)
                Configuration.getInstance().userAgentValue = "Mozilla/5.0 (Android Mobile App; GuessTheBeat/1.21)"

                // Czyszczenie starej pamięci podręcznej kafelków z błędem
                try {
                    val cacheDir = Configuration.getInstance().osmdroidTileCache
                    if (cacheDir.exists()) {
                        cacheDir.deleteRecursively()
                    }
                } catch (_: Exception) {}

                MapView(ctx).apply {
                    setTileSource(OpenStreetMapFrTileSource)
                    setMultiTouchControls(true)
                    controller.setZoom(14.0)
                    controller.setCenter(GeoPoint(targetLat, targetLng))
                }
            },
            update = { mapView ->
                mapView.overlays.clear()
                val geoPoint = GeoPoint(targetLat, targetLng)
                mapView.controller.setCenter(geoPoint)

                if (hasRecordedLocation) {
                    // Tworzenie marker'a (pinezki) dla najwyższego wyniku
                    val marker = Marker(mapView).apply {
                        position = geoPoint
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "Najwyższy wynik: ${stats?.bestScore ?: 0} pkt"
                        snippet = "${stats?.nickname ?: "Gracz"} • ${stats?.highScoreLocationName ?: "Strefa wyniku"}"
                        setOnMarkerClickListener { m, _ ->
                            if (m.isInfoWindowShown) {
                                m.closeInfoWindow()
                            } else {
                                m.showInfoWindow()
                            }
                            true
                        }
                    }
                    mapView.overlays.add(marker)
                    marker.showInfoWindow()

                    // Tworzenie okręgu/strefy wokół wyniku (promień 600m)
                    val circlePoints = Polygon.pointsAsCircle(geoPoint, 600.0)
                    val circle = Polygon(mapView).apply {
                        points = circlePoints
                        fillPaint.color = AndroidColor.argb(70, 0, 229, 255)
                        outlinePaint.color = AndroidColor.argb(200, 0, 229, 255)
                        outlinePaint.strokeWidth = 4f
                        setOnClickListener { _, _, _ ->
                            // Przechwytujemy kliknięcie w koło strefy, żeby nie otwierać pustego dymka
                            true
                        }
                    }
                    mapView.overlays.add(circle)
                } else if (currentLocation != null) {
                    // Marker dla obecnej lokalizacji gracza przed wyznaczeniem strefy wyniku
                    val currentMarker = Marker(mapView).apply {
                        position = GeoPoint(currentLocation!!.latitude, currentLocation!!.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "Twoja obecna lokalizacja"
                        snippet = "Zagraj w grę, aby ustalić strefę rekordu!"
                        setOnMarkerClickListener { m, _ ->
                            if (m.isInfoWindowShown) {
                                m.closeInfoWindow()
                            } else {
                                m.showInfoWindow()
                            }
                            true
                        }
                    }
                    mapView.overlays.add(currentMarker)
                }

                // Renderowanie stref i pinezek znajomych na mapie tylko gdy włączone
                if (showFriendsOnMap) {
                    for (friend in friendsStats) {
                        if (friend.highScoreLat != null && friend.highScoreLng != null) {
                            val friendGeoPoint = GeoPoint(friend.highScoreLat, friend.highScoreLng)
                            val friendMarker = Marker(mapView).apply {
                                position = friendGeoPoint
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                title = "👥 Znajomy: ${friend.nickname} (${friend.bestScore} pkt)"
                                snippet = "Strefa znajomego: ${friend.highScoreLocationName ?: "Miejsce rekordu"}"
                                setOnMarkerClickListener { m, _ ->
                                    if (m.isInfoWindowShown) {
                                        m.closeInfoWindow()
                                    } else {
                                        m.showInfoWindow()
                                    }
                                    true
                                }
                            }
                            mapView.overlays.add(friendMarker)

                            val friendCircle = Polygon(mapView).apply {
                                points = Polygon.pointsAsCircle(friendGeoPoint, 600.0)
                                fillPaint.color = AndroidColor.argb(60, 186, 104, 200) // Purpurowy dla znajomych
                                outlinePaint.color = AndroidColor.argb(200, 186, 104, 200)
                                outlinePaint.strokeWidth = 3f
                                setOnClickListener { _, _, _ -> true }
                            }
                            mapView.overlays.add(friendCircle)
                        }
                    }
                }

                mapView.invalidate()
            }
        )

        // Górna karta ze statystykami i informacją o strefie rekordu
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Strefa Rekordu",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(onClick = onRefreshStats) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Odśwież",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Gracz: ${stats?.nickname ?: userProfile?.nickname ?: "Gracz"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Rekord: ${stats?.bestScore ?: 0} pkt",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (hasRecordedLocation) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = stats?.highScoreLocationName ?: "Zapisana strefa",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pokaż strefy znajomych na mapie",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = showFriendsOnMap,
                            onCheckedChange = { showFriendsOnMap = it }
                        )
                    }

                    if (!hasPermission) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Zezwól na lokalizację")
                        }
                    } else if (!hasRecordedLocation && currentLocation != null && (stats?.bestScore ?: 0) > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                val uid = currentUserId ?: return@Button
                                val loc = currentLocation ?: return@Button
                                scope.launch {
                                    statsRepository.updateHighScoreLocation(
                                        uid = uid,
                                        lat = loc.latitude,
                                        lng = loc.longitude,
                                        locationName = loc.placeName
                                    )
                                    statusMessage = "Oznaczono obecną lokalizację dla rekordu!"
                                    onRefreshStats()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Przypisz obecną pozycję do rekordu")
                        }
                    }
                }
            }

            if (statusMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Snackbar(
                    action = {
                        TextButton(onClick = { statusMessage = null }) {
                            Text("OK", color = MaterialTheme.colorScheme.inverseOnSurface)
                        }
                    }
                ) {
                    Text(statusMessage!!)
                }
            }
        }

        // Informacja na dole jeśli brak rekordu z lokalizacją
        if (!hasRecordedLocation) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.BottomCenter),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
                )
            ) {
                Text(
                    text = "📍 Pobij swój rekord podczas rozgrywki z włączoną lokalizacją, a Twoja strefa rekordu zostanie zaznaczona pinezką na mapie!",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
