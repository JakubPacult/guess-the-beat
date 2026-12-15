package com.example.guessthebeat.ui.screens.map

import android.Manifest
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
    onBackToMenu: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statsRepository = remember { StatsRepository() }
    val friendsRepository = remember { FriendsRepository() }
    val locationHelper = remember { LocationHelper(context) }

    var userLocation by remember { mutableStateOf<UserLocationData?>(null) }
    var locationError by remember { mutableStateOf<String?>(null) }
    var showFriendsOnMap by remember { mutableStateOf(true) }
    var allStats by remember { mutableStateOf<List<PlayerStats>>(emptyList()) }
    var myStats by remember { mutableStateOf<PlayerStats?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            scope.launch {
                val loc = locationHelper.getCurrentLocation()
                if (loc != null) {
                    userLocation = loc
                    val uid = currentUserId
                    if (uid != null) {
                        statsRepository.updateHighScoreLocation(
                            uid = uid,
                            lat = loc.latitude,
                            lng = loc.longitude,
                            locationName = loc.placeName
                        )
                    }
                } else {
                    locationError = "Nie udało się pobrać lokalizacji."
                }
            }
        } else {
            locationError = "Brak uprawnień do lokalizacji."
        }
    }

    LaunchedEffect(currentUserId) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )

        val uid = currentUserId
        if (uid != null) {
            val friendUids = friendsRepository.getAcceptedFriendUids(uid)
            val allUids = friendUids + uid
            allStats = friendsRepository.getUsersStats(allUids)
            myStats = allStats.find { it.uid == uid }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🗺️ Mapa Stref i Wyników",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pokaż znajomych", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(4.dp))
                Switch(
                    checked = showFriendsOnMap,
                    onCheckedChange = { showFriendsOnMap = it }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Karta bieżącej lokalizacji i strefy
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userLocation?.placeName ?: "Lokalizacja w toku...",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Twój najlepszy wynik: ${myStats?.bestScore ?: 0} pkt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch {
                            val loc = locationHelper.getCurrentLocation()
                            if (loc != null) {
                                userLocation = loc
                            } else {
                                locationError = "Nie udało się odświeżyć lokalizacji."
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Odśwież lokalizację", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Mapa OpenStreetMap (OsmDroid)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(OpenStreetMapFrTileSource)
                        setMultiTouchControls(true)
                        controller.setZoom(15.0)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { mapView ->
                    mapView.overlays.clear()

                    val targetPoint = if (userLocation != null) {
                        GeoPoint(userLocation!!.latitude, userLocation!!.longitude)
                    } else if (myStats?.highScoreLat != null && myStats?.highScoreLng != null) {
                        GeoPoint(myStats!!.highScoreLat!!, myStats!!.highScoreLng!!)
                    } else {
                        GeoPoint(52.2297, 21.0122)
                    }

                    mapView.controller.setCenter(targetPoint)

                    val statsToDisplay = if (showFriendsOnMap) allStats else allStats.filter { it.uid == currentUserId }

                    for (st in statsToDisplay) {
                        if (st.highScoreLat != null && st.highScoreLng != null) {
                            val p = GeoPoint(st.highScoreLat!!, st.highScoreLng!!)

                            val marker = Marker(mapView).apply {
                                position = p
                                title = "${st.nickname} (${st.bestScore} pkt)"
                                snippet = st.highScoreLocationName ?: "Strefa gracza"
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            }
                            mapView.overlays.add(marker)

                            val circlePolygon = Polygon(mapView).apply {
                                points = Polygon.pointsAsCircle(p, 600.0)
                                fillColor = if (st.uid == currentUserId) AndroidColor.argb(50, 0, 230, 118) else AndroidColor.argb(40, 68, 138, 255)
                                strokeColor = if (st.uid == currentUserId) AndroidColor.rgb(0, 230, 118) else AndroidColor.rgb(68, 138, 255)
                                strokeWidth = 3.0f
                            }
                            mapView.overlays.add(circlePolygon)
                        }
                    }

                    mapView.invalidate()
                }
            )
        }

        val err = locationError
        if (err != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
    }
}
