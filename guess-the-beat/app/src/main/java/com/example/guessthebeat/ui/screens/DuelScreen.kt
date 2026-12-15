package com.example.guessthebeat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.guessthebeat.DeezerPlaylist
import com.example.guessthebeat.MusicPlayer
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.SongSuggestion
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.data.firebase.DuelMatch
import com.example.guessthebeat.data.firebase.DuelPlayerState
import com.example.guessthebeat.data.firebase.DuelRepository
import com.example.guessthebeat.data.firebase.DuelRoundHistory
import com.example.guessthebeat.data.firebase.FriendsRepository
import com.example.guessthebeat.getAvatarDrawableRes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val AvailableLobbyPlaylists = listOf(
    DeezerPlaylist(1115594221, "Pop Top", "Świeże hity popowe"),
    DeezerPlaylist(1447230235, "Top 50", "Obecnie na czasie"),
    DeezerPlaylist(3227703762, "Rock Classics", "Ponadczasowe hymny rockowe"),
    DeezerPlaylist(1963962142, "Polski Rap", "Najlepsze kawałki PL rap"),
    DeezerPlaylist(5123717724, "Hity lat 2000+", "Największe przeboje XXI wieku")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuelScreen(
    currentUserId: String?,
    userProfile: UserProfile?,
    musicPlayer: MusicPlayer,
    onNavigateToFriends: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val duelRepository = remember { DuelRepository() }
    val friendsRepository = remember { FriendsRepository() }

    var activeMatchId by remember { mutableStateOf<String?>(null) }
    var activeMatch by remember { mutableStateOf<DuelMatch?>(null) }
    var userFriends by remember { mutableStateOf<List<PlayerStats>>(emptyList()) }
    var showInviteDialog by remember { mutableStateOf(false) }

    var pendingInvitations by remember { mutableStateOf<List<DuelMatch>>(emptyList()) }
    var activeMatchesList by remember { mutableStateOf<List<DuelMatch>>(emptyList()) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Wyszukiwanie playlisty w lobby przez Hosta
    var lobbySearchQuery by remember { mutableStateOf("") }
    var lobbySearchResults by remember { mutableStateOf<List<DeezerPlaylist>>(emptyList()) }
    var isLobbySearching by remember { mutableStateOf(false) }

    // Gra w rundzie
    var userGuess by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<SongSuggestion>>(emptyList()) }
    var currentSongTitle by remember { mutableStateOf("") }
    var currentSongArtist by remember { mutableStateOf("") }
    var currentCoverUrl by remember { mutableStateOf("") }
    var hasAnsweredCurrentRound by remember { mutableStateOf(false) }
    var guessFeedback by remember { mutableStateOf<String?>(null) }

    // Rozwijana lista historii rund na podsumowaniu
    var showRoundsHistory by remember { mutableStateOf(false) }

    // Tykający zegar i punkty w rundzie (zawsze zsynchronizowany lokalnie)
    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Ticker odliczający czas płynnie co 50ms
    LaunchedEffect(activeMatch?.phase, activeMatch?.currentRound) {
        while (true) {
            currentTimeMs = System.currentTimeMillis()
            delay(50L)
        }
    }

    // Słuchacz zaproszeń do pojedynku i meczy w czasie rzeczywistym
    DisposableEffect(currentUserId) {
        val uid = currentUserId
        if (uid != null) {
            val regInvites = duelRepository.listenToPendingInvitations(uid) { matches ->
                pendingInvitations = matches
            }
            val regMatches = duelRepository.listenToActiveUserMatches(uid) { matches ->
                activeMatchesList = matches
            }
            onDispose {
                regInvites.remove()
                regMatches.remove()
            }
        } else {
            onDispose {}
        }
    }

    // Słuchacz aktywnego pojedynczego meczu
    DisposableEffect(activeMatchId) {
        val matchId = activeMatchId
        if (matchId != null) {
            val reg = duelRepository.listenToSingleMatch(matchId) { updated ->
                activeMatch = updated
            }
            onDispose { reg.remove() }
        } else {
            onDispose {}
        }
    }

    // Odświeżanie listy znajomych do zaproszenia
    LaunchedEffect(currentUserId) {
        if (currentUserId != null) {
            val uids = friendsRepository.getAcceptedFriendUids(currentUserId)
            userFriends = friendsRepository.getUsersStats(uids)
        }
    }

    val currentRound = activeMatch?.currentRound ?: 0
    val phase = activeMatch?.phase ?: "guess"
    val matchStatus = activeMatch?.status ?: ""
    val trackIds = activeMatch?.trackIds ?: emptyList()

    // Zawsze lokalny start rundy dla płynnego zegara niezależnego od przesunięcia zegarów urządzeń
    var roundStartLocalMs by remember(matchStatus, phase, currentRound) { mutableLongStateOf(System.currentTimeMillis()) }

    val localElapsedRoundMs = (currentTimeMs - roundStartLocalMs).coerceIn(0L, 15000L)
    val currentPointsPool = maxOf(0, 5000 - ((localElapsedRoundMs * 5000) / 15000L).toInt())
    val roundTimeProgress = (1.0f - (localElapsedRoundMs.toFloat() / 15000f)).coerceIn(0f, 1f)

    val revealElapsedMs = (currentTimeMs - roundStartLocalMs).coerceIn(0L, 5000L)
    val revealTimeProgress = (1.0f - (revealElapsedMs.toFloat() / 5000f)).coerceIn(0f, 1f)

    // Odtwarzanie piosenki po zmianie rundy
    LaunchedEffect(matchStatus, phase, currentRound) {
        if (matchStatus == "playing" && phase == "guess" && trackIds.isNotEmpty() && currentRound in trackIds.indices) {
            val trackId = trackIds[currentRound]
            hasAnsweredCurrentRound = false
            userGuess = ""
            suggestions = emptyList()
            guessFeedback = null

            val res = musicPlayer.loadAndPlaySong(
                trackId = trackId,
                durationMillis = 15000L,
                onSongFinished = {
                    musicPlayer.stop()
                },
                onNetworkError = {
                    musicPlayer.stop()
                }
            )

            if (res != null) {
                currentSongTitle = res.first
                currentSongArtist = res.second
                currentCoverUrl = res.third
            }
        } else if (phase == "reveal" || matchStatus == "finished") {
            // Natychmiastowe ZATRZYMANIE odtwarzacza po zakończeniu rundy
            musicPlayer.stop()
        }
    }

    val isHost = activeMatch?.hostUid == currentUserId
    val players = activeMatch?.players ?: emptyMap()
    val hostPlayer = players[activeMatch?.hostUid]
    val guestPlayer = players[activeMatch?.guestUid]

    // Automatyczne przejście do Reveal gdy obaj odpowiedzieli LUB minął limit 15s (tylko Host)
    LaunchedEffect(matchStatus, phase, currentRound, players, localElapsedRoundMs) {
        if (isHost && matchStatus == "playing" && phase == "guess") {
            val hostAnswered = (hostPlayer?.answeredRound ?: -1) >= currentRound
            val guestAnswered = (guestPlayer?.answeredRound ?: -1) >= currentRound
            val timeExpired = localElapsedRoundMs >= 15000L

            if ((hostAnswered && guestAnswered) || timeExpired) {
                val isHostCorrect = (hostPlayer?.answeredRound == currentRound) && (hostPlayer.lastGuessCorrect)
                val hostPts = if (isHostCorrect) hostPlayer?.roundScore ?: 0 else 0

                val isGuestCorrect = (guestPlayer?.answeredRound == currentRound) && (guestPlayer.lastGuessCorrect)
                val guestPts = if (isGuestCorrect) guestPlayer?.roundScore ?: 0 else 0

                // Zapisz historię rundy przed przejściem do Reveal
                val historyItem = DuelRoundHistory(
                    roundNumber = currentRound + 1,
                    songTitle = currentSongTitle,
                    songArtist = currentSongArtist,
                    coverUrl = currentCoverUrl,
                    hostAnswer = if (isHostCorrect) hostPlayer?.lastGuessTitle.orEmpty() else if (hostPlayer?.answeredRound == currentRound) hostPlayer.lastGuessTitle else "Brak",
                    hostCorrect = isHostCorrect,
                    hostPoints = hostPts,
                    guestAnswer = if (isGuestCorrect) guestPlayer?.lastGuessTitle.orEmpty() else if (guestPlayer?.answeredRound == currentRound) guestPlayer.lastGuessTitle else "Brak",
                    guestCorrect = isGuestCorrect,
                    guestPoints = guestPts
                )
                duelRepository.addRoundHistory(activeMatch!!.id, historyItem)
                duelRepository.updatePhase(activeMatch!!.id, "reveal", currentRound, 5000L)
            }
        }
    }

    // Automatyczne przejście z Reveal (5s) do następnej rundy (tylko Host)
    LaunchedEffect(matchStatus, phase, currentRound) {
        if (isHost && matchStatus == "playing" && phase == "reveal") {
            delay(5000L)
            val nextRound = currentRound + 1
            val totalRounds = activeMatch?.totalRounds ?: 5
            if (nextRound < totalRounds && nextRound < trackIds.size) {
                duelRepository.updatePhase(activeMatch!!.id, "guess", nextRound, 15000L)
            } else {
                duelRepository.finishMatch(activeMatch!!.id)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            // EKRAN 1: Brak aktywnego meczu -> Zapraszanie i aktywne mecze
            activeMatch == null || matchStatus == "rejected" -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SportsEsports,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "⚔️ Pojedynek (Duel)",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { showInviteDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Zaproś znajomego do pojedynku", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Sekcja 1: Wyzwania otrzymane
                    if (pendingInvitations.isNotEmpty()) {
                        Text(
                            text = "📥 Otrzymane wyzwania (${pendingInvitations.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.align(Alignment.Start)
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 350.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(pendingInvitations) { match ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${match.hostNickname} zaprasza Cię do Pojedynku!",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        duelRepository.acceptMatch(match.id)
                                                        activeMatchId = match.id
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                                            ) {
                                                Text("Graj", fontWeight = FontWeight.Bold)
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        duelRepository.rejectMatch(match.id)
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = "Odrzuć", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Sekcja 2: Aktywne mecze i lobby
                    if (activeMatchesList.isNotEmpty()) {
                        Text(
                            text = "🎮 Twoje mecze i lobby (${activeMatchesList.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.Start)
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 350.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(activeMatchesList) { match ->
                                val opponentNick = if (match.hostUid == currentUserId) match.guestNickname else match.hostNickname
                                val statusText = when (match.status) {
                                    "invited" -> "Oczekiwanie na odpowiedź ${match.guestNickname}..."
                                    "lobby" -> "Lobby (Ustawienia i Gotowość)"
                                    "playing" -> "Rozgrywka w toku (Runda ${match.currentRound + 1})"
                                    "finished" -> "Mecz zakończony"
                                    else -> match.status
                                }

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            activeMatchId = match.id
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Pojedynek vs $opponentNick", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Icon(Icons.Default.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    if (pendingInvitations.isEmpty() && activeMatchesList.isEmpty() && userFriends.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Dodaj znajomych w zakładce Znajomi, aby móc rzucać im wyzwania w trybie Duel!",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                TextButton(onClick = onNavigateToFriends) {
                                    Text("Przejdź do zakładki Znajomi")
                                }
                            }
                        }
                    }
                }
            }

            // EKRAN 2: LOBBY PRZED GRĄ (status == "invited" lub "lobby")
            matchStatus == "invited" || matchStatus == "lobby" -> {
                val match = activeMatch!!
                var selectedTotalRounds by remember(match.totalRounds) { mutableIntStateOf(match.totalRounds) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "🎮 Lobby Pojedynku",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Karta Graczy
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerLobbyCard(
                            nickname = match.hostNickname,
                            isReady = match.players[match.hostUid]?.ready == true,
                            roleText = "Host"
                        )

                        Text("VS", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.secondary)

                        PlayerLobbyCard(
                            nickname = match.guestNickname,
                            isReady = match.players[match.guestUid]?.ready == true,
                            roleText = "Gość"
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (match.status == "invited") {
                        if (!isHost) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${match.hostNickname} zaprasza Cię do pojedynku!",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Button(
                                            onClick = { scope.launch { duelRepository.acceptMatch(match.id) } },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                                        ) {
                                            Text("Zaakceptuj", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { scope.launch { duelRepository.rejectMatch(match.id); activeMatchId = null } }
                                        ) {
                                            Text("Odrzuć", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        } else {
                            Text("Oczekiwanie na akceptację zaproszenia przez ${match.guestNickname}...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        // Status == "lobby"
                        val myState = match.players[currentUserId]
                        val isReady = myState?.ready == true

                        // Wybór Ustawień Meczu przez Hosta
                        if (isHost) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("⚙️ Ustawienia Meczu (Host)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Text("Liczba rund: $selectedTotalRounds", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(listOf(3, 4, 5, 6, 7, 8, 9, 10)) { rounds ->
                                            FilterChip(
                                                selected = selectedTotalRounds == rounds,
                                                onClick = {
                                                    selectedTotalRounds = rounds
                                                    scope.launch {
                                                        duelRepository.updateMatchSettings(
                                                            match.id,
                                                            match.playlistId,
                                                            match.playlistName,
                                                            rounds
                                                        )
                                                    }
                                                },
                                                label = { Text("$rounds rund") }
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Text("Wyszukaj playlistę z Deezer:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Wysokość pola wyszukiwania dopasowana do przycisku z lupą (52.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = lobbySearchQuery,
                                            onValueChange = { lobbySearchQuery = it },
                                            placeholder = { Text("np. Rock, Pop, Taylor Swift...", fontSize = 13.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )

                                        Button(
                                            onClick = {
                                                if (lobbySearchQuery.isNotBlank()) {
                                                    isLobbySearching = true
                                                    scope.launch {
                                                        val res = musicPlayer.searchPlaylists(lobbySearchQuery)
                                                        lobbySearchResults = res ?: emptyList()
                                                        isLobbySearching = false
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxHeight()
                                        ) {
                                            if (isLobbySearching) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                                            } else {
                                                Icon(Icons.Default.Search, contentDescription = null)
                                            }
                                        }
                                    }

                                    if (lobbySearchResults.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text("Wyniki wyszukiwania:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(lobbySearchResults) { pl ->
                                                Card(
                                                    modifier = Modifier
                                                        .width(130.dp)
                                                        .clickable {
                                                            scope.launch {
                                                                duelRepository.updateMatchSettings(
                                                                    match.id,
                                                                    pl.id,
                                                                    pl.name,
                                                                    selectedTotalRounds
                                                                )
                                                            }
                                                        },
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = CardDefaults.cardColors(
                                                        containerColor = if (match.playlistId == pl.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                                    ),
                                                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                                                ) {
                                                    Column(modifier = Modifier.padding(8.dp)) {
                                                        if (pl.imageUrl.isNotBlank()) {
                                                            Card(
                                                                shape = RoundedCornerShape(8.dp),
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(80.dp)
                                                            ) {
                                                                AsyncImage(
                                                                    model = pl.imageUrl,
                                                                    contentDescription = pl.name,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            }
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                        }
                                                        Text(
                                                            text = pl.name,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            maxLines = 1,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = pl.description,
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("Polecane playlisty:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(AvailableLobbyPlaylists) { pl ->
                                            FilterChip(
                                                selected = match.playlistId == pl.id,
                                                onClick = {
                                                    scope.launch {
                                                        duelRepository.updateMatchSettings(
                                                            match.id,
                                                            pl.id,
                                                            pl.name,
                                                            selectedTotalRounds
                                                        )
                                                    }
                                                },
                                                label = { Text(pl.name) }
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                        } else {
                            // Informacja dla Gościa o wybranej playliście i liczbie rund
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("📋 Zasady pojedynku:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("• Liczba rund: ${match.totalRounds}", color = MaterialTheme.colorScheme.onSurface)
                                    Text("• Playlista: ${match.playlistName.ifBlank { "Pop Top" }}", color = MaterialTheme.colorScheme.onSurface)
                                    Text("• 15s na rundę (start od 5000 pkt, ubywa z czasem)", color = MaterialTheme.colorScheme.onSurface)
                                    Text("• Możesz strzelać wielokrotnie aż do trafienia!", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        Button(
                            onClick = {
                                val uid = currentUserId ?: return@Button
                                scope.launch {
                                    duelRepository.setPlayerReady(match.id, uid, !isReady)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReady) Color(0xFF00E676) else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(if (isReady) "✅ Jesteś Gotowy (Kliknij aby odznaczyć)" else "Oznacz jako Gotowy")
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (isHost) {
                            val bothReady = (hostPlayer?.ready == true) && (guestPlayer?.ready == true)
                            Button(
                                onClick = {
                                    val pid = if (match.playlistId != 0L) match.playlistId else 1115594221L
                                    val rounds = match.totalRounds.coerceIn(3, 10)
                                    scope.launch {
                                        isLoading = true
                                        val tracks = musicPlayer.loadPlaylist(pid) ?: emptyList()
                                        val validTracks = mutableListOf<Long>()
                                        for (tid in tracks.shuffled()) {
                                            if (musicPlayer.testLoadSong(tid)) {
                                                validTracks.add(tid)
                                                if (validTracks.size >= rounds) break
                                            }
                                        }
                                        if (validTracks.size >= 3) {
                                            duelRepository.startCountdownAndGame(match.id, validTracks, rounds)
                                        } else {
                                            errorMessage = "Za mało piosenek z podglądem audio w tej playliście."
                                        }
                                        isLoading = false
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                enabled = bothReady && !isLoading,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                } else {
                                    Text("🚀 ROZPOCZNIJ POJEDYNEK", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    val err = errorMessage
                    if (err != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(err, color = MaterialTheme.colorScheme.error)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    TextButton(onClick = { activeMatchId = null; activeMatch = null }) {
                        Text("Opuść lobby")
                    }
                }
            }

            // EKRAN 3: ROZGRYWKA (status == "playing")
            matchStatus == "playing" -> {
                val match = activeMatch!!
                val myState = match.players[currentUserId]
                val opponentUid = if (isHost) match.guestUid else match.hostUid
                val opponentState = match.players[opponentUid]

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Nagłówek z awatarami obu graczy i punktami
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerHeaderChip(
                            nickname = myState?.nickname ?: "Ty",
                            score = myState?.score ?: 0,
                            avatarId = userProfile?.avatarId ?: "default_beat",
                            isPrimary = true
                        )

                        Text("Runda ${currentRound + 1}/${match.totalRounds}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)

                        PlayerHeaderChip(
                            nickname = opponentState?.nickname ?: "Rywal",
                            score = opponentState?.score ?: 0,
                            avatarId = userFriends.find { it.uid == opponentUid }?.avatarId ?: "default_beat",
                            isPrimary = false
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (phase == "guess") {
                        // FAZA ZGADYWANIA (15s z ubywającymi punktami)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🎵 Zgadnij piosenkę!", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)

                                Spacer(modifier = Modifier.height(6.dp))

                                // Ticker punktów w rundzie
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Do zdobycia: $currentPointsPool pkt",
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Pasek czasu 15s (synchronizowany)
                                LinearProgressIndicator(
                                    progress = { roundTimeProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Komunikat o błędnym lub poprawnym strzale bezpośrednio NAD polem wyszukiwania
                                val fb = guessFeedback
                                if (fb != null) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (fb.contains("BRAWO")) Color(0xFF00E676).copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer
                                        )
                                    ) {
                                        Text(
                                            text = fb,
                                            modifier = Modifier.padding(10.dp),
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            color = if (fb.contains("BRAWO")) Color(0xFF00E676) else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                OutlinedTextField(
                                    value = userGuess,
                                    onValueChange = { input ->
                                        userGuess = input
                                        if (input.length >= 2) {
                                            scope.launch {
                                                suggestions = musicPlayer.searchTracks(input)
                                            }
                                        } else {
                                            suggestions = emptyList()
                                        }
                                    },
                                    label = { Text("Wpisz tytuł lub wykonawcę...") },
                                    singleLine = true,
                                    enabled = !hasAnsweredCurrentRound,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                // Podpowiedzi z możliwością wielokrotnego strzelania
                                if (suggestions.isNotEmpty() && !hasAnsweredCurrentRound) {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 140.dp)
                                    ) {
                                        items(suggestions) { song ->
                                            Text(
                                                text = "${song.title} - ${song.artist}",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val isCorrect = song.title.equals(currentSongTitle, ignoreCase = true)
                                                        if (isCorrect) {
                                                            userGuess = song.title
                                                            suggestions = emptyList()
                                                            hasAnsweredCurrentRound = true
                                                            guessFeedback = "🎉 BRAWO! Trafiłeś! (+${currentPointsPool} pkt)"

                                                            scope.launch {
                                                                duelRepository.submitAnswer(
                                                                    matchId = match.id,
                                                                    uid = currentUserId!!,
                                                                    round = currentRound,
                                                                    isCorrect = true,
                                                                    guessTitle = song.title,
                                                                    earnedPoints = currentPointsPool,
                                                                    currentScore = myState?.score ?: 0
                                                                )
                                                            }
                                                        } else {
                                                            guessFeedback = "❌ Błędny strzał! Spróbuj ponownie."
                                                        }
                                                    }
                                                    .padding(vertical = 8.dp, horizontal = 12.dp),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                if (hasAnsweredCurrentRound) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("⏳ Zapisano odpowiedź! Oczekiwanie na rywala...", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Komunikat o błędnym lub poprawnym strzale na samym dole (żeby nie nachodził na wyszukiwarkę)
                        val fb = guessFeedback
                        if (fb != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (fb.contains("BRAWO")) Color(0xFF00E676).copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Text(
                                    text = fb,
                                    modifier = Modifier.padding(12.dp),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = if (fb.contains("BRAWO")) Color(0xFF00E676) else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    } else if (phase == "reveal") {
                        // FAZA PODSUMOWANIA OBECNEJ RUNDY (TYLKO DANE BIEŻĄCEJ RUNDY)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🎉 Wynik Rundy ${currentRound + 1}!", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)

                                Spacer(modifier = Modifier.height(8.dp))

                                // Pasek czasu 5 sekund
                                LinearProgressIndicator(
                                    progress = { revealTimeProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                if (currentCoverUrl.isNotBlank()) {
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(90.dp)
                                    ) {
                                        AsyncImage(
                                            model = currentCoverUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                Text("Tytuł: $currentSongTitle", fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text("Artysta: $currentSongArtist", color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f), textAlign = TextAlign.Center)

                                Spacer(modifier = Modifier.height(20.dp))

                                val isMyCorrect = (myState?.answeredRound == currentRound) && (myState.lastGuessCorrect)
                                val myRoundPts = if (isMyCorrect) myState?.roundScore ?: 0 else 0

                                val isOpponentCorrect = (opponentState?.answeredRound == currentRound) && (opponentState.lastGuessCorrect)
                                val opponentRoundPts = if (isOpponentCorrect) opponentState?.roundScore ?: 0 else 0

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Card(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("Ty", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (isMyCorrect) "✅ +$myRoundPts pkt" else "❌ 0 pkt",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 14.sp,
                                                color = if (isMyCorrect) Color(0xFF00E676) else MaterialTheme.colorScheme.error
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (isMyCorrect) myState?.lastGuessTitle.orEmpty() else if (myState?.answeredRound == currentRound) myState.lastGuessTitle else "Brak",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Card(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = opponentState?.nickname ?: "Rywal",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.secondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (isOpponentCorrect) "✅ +$opponentRoundPts pkt" else "❌ 0 pkt",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 14.sp,
                                                color = if (isOpponentCorrect) Color(0xFF00E676) else MaterialTheme.colorScheme.error
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (isOpponentCorrect) opponentState?.lastGuessTitle.orEmpty() else if (opponentState?.answeredRound == currentRound) opponentState.lastGuessTitle else "Brak",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // EKRAN 4: PODSUMOWANIE MECZU Z ROZWIJANĄ HISTORIĄ RUND (status == "finished")
            matchStatus == "finished" -> {
                val match = activeMatch!!
                val myState = match.players[currentUserId]
                val opponentUid = if (isHost) match.guestUid else match.hostUid
                val opponentState = match.players[opponentUid]
                val myScore = myState?.score ?: 0
                val opponentScore = opponentState?.score ?: 0
                val opponentNick = opponentState?.nickname ?: "Rywal"

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val (winnerText, winnerColor) = when {
                        myScore > opponentScore -> "Wygrywasz Pojedynek!" to Color(0xFFFFD700)
                        myScore < opponentScore -> "Zwyciężył $opponentNick" to MaterialTheme.colorScheme.secondary
                        else -> "🤝 Remis!" to MaterialTheme.colorScheme.primary
                    }

                    val isWinner = myScore > opponentScore

                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(animationSpec = tween(700)) + scaleIn(animationSpec = tween(700, easing = FastOutSlowInEasing))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isWinner) Color(0xFFFFD700).copy(alpha = 0.25f) else MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(3.dp, if (isWinner) Color(0xFFFFD700) else MaterialTheme.colorScheme.primary),
                                modifier = Modifier.size(110.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isWinner) Icons.Default.EmojiEvents else Icons.Default.SportsEsports,
                                        contentDescription = null,
                                        tint = if (isWinner) Color(0xFFFFD700) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(60.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = winnerText,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = winnerColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Końcowy wynik z ${match.totalRounds} rund:", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlayerHeaderChip(
                                    nickname = myState?.nickname ?: "Ty",
                                    score = myScore,
                                    avatarId = userProfile?.avatarId ?: "default_beat",
                                    isPrimary = true
                                )

                                Text("VS", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)

                                PlayerHeaderChip(
                                    nickname = opponentNick,
                                    score = opponentScore,
                                    avatarId = userFriends.find { it.uid == opponentUid }?.avatarId ?: "default_beat",
                                    isPrimary = false
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Rozwijana historia rund
                    OutlinedButton(
                        onClick = { showRoundsHistory = !showRoundsHistory },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(if (showRoundsHistory) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (showRoundsHistory) "Ukryj szczegóły rund" else "Pokaż szczegóły rozegranych rund (${match.history.size})")
                    }

                    AnimatedVisibility(visible = showRoundsHistory) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (match.history.isEmpty()) {
                                Text("Brak zapisanej historii rund.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                match.history.forEach { item ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Runda ${item.roundNumber}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                Text("${item.songTitle} - ${item.songArtist}", style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Ty: ${if (item.hostCorrect) "✅ +${item.hostPoints} pkt" else "❌"}", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                                Text("Rywal: ${if (item.guestCorrect) "✅ +${item.guestPoints} pkt" else "❌"}", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Button(
                        onClick = { activeMatchId = null; activeMatch = null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Powrót do lobby", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // DIALOG ZAPRASZANIA ZNAJOMEGO
        if (showInviteDialog) {
            AlertDialog(
                onDismissRequest = { showInviteDialog = false },
                title = { Text("Wybierz znajomego do pojedynku") },
                text = {
                    if (userFriends.isEmpty()) {
                        Text("Brak dodanych znajomych.")
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                            items(userFriends) { friend ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showInviteDialog = false
                                            val uid = currentUserId ?: return@clickable
                                            val myNick = userProfile?.nickname ?: "Gracz"
                                            scope.launch {
                                                duelRepository.createMatch(uid, myNick, friend.uid, friend.nickname)
                                                    .onSuccess { mid ->
                                                        activeMatchId = mid
                                                    }
                                            }
                                        }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(friend.nickname, fontWeight = FontWeight.Bold)
                                    Text("${friend.bestScore} pkt", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showInviteDialog = false }) {
                        Text("Zamknij")
                    }
                }
            )
        }
    }
}

@Composable
private fun PlayerHeaderChip(
    nickname: String,
    score: Int,
    avatarId: String = "default_beat",
    isPrimary: Boolean
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPrimary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                modifier = Modifier.size(32.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Image(
                    painter = painterResource(id = getAvatarDrawableRes(avatarId)),
                    contentDescription = nickname,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column {
                Text(
                    text = nickname,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (isPrimary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1
                )
                Text(
                    text = "$score pkt",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun PlayerLobbyCard(
    nickname: String,
    isReady: Boolean,
    roleText: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isReady) Color(0xFF00E676).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(roleText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(nickname, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = if (isReady) Color(0xFF00E676) else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = if (isReady) "Gotowy" else "Niegotowy",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
