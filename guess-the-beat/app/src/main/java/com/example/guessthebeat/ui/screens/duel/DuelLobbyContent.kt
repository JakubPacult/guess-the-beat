package com.example.guessthebeat.ui.screens.duel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.guessthebeat.DeezerPlaylist
import com.example.guessthebeat.MusicPlayer
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.data.firebase.DuelMatch
import com.example.guessthebeat.data.firebase.DuelRepository
import kotlinx.coroutines.launch

val AvailableLobbyPlaylists = listOf(
    DeezerPlaylist(1115594221, "Pop Top", "Świeże hity popowe"),
    DeezerPlaylist(1447230235, "Top 50", "Obecnie na czasie"),
    DeezerPlaylist(3227703762, "Rock Classics", "Ponadczasowe hymny rockowe"),
    DeezerPlaylist(1963962142, "Polski Rap", "Najlepsze kawałki PL rap"),
    DeezerPlaylist(5123717724, "Hity lat 2000+", "Największe przeboje XXI wieku")
)

@Composable
fun DuelLobbyContent(
    currentUserId: String?,
    userProfile: UserProfile?,
    activeMatch: DuelMatch?,
    matchStatus: String,
    pendingInvitations: List<DuelMatch>,
    activeMatchesList: List<DuelMatch>,
    userFriends: List<PlayerStats>,
    musicPlayer: MusicPlayer,
    duelRepository: DuelRepository,
    onSelectMatch: (String) -> Unit,
    onOpenInviteDialog: () -> Unit,
    onNavigateToFriends: () -> Unit,
    onLeaveLobby: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var lobbySearchQuery by remember { mutableStateOf("") }
    var lobbySearchResults by remember { mutableStateOf<List<DeezerPlaylist>>(emptyList()) }
    var isLobbySearching by remember { mutableStateOf(false) }

    val isHost = activeMatch?.hostUid == currentUserId
    val players = activeMatch?.players ?: emptyMap()
    val hostPlayer = players[activeMatch?.hostUid]
    val guestPlayer = players[activeMatch?.guestUid]

    if (activeMatch == null || matchStatus == "rejected") {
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
                onClick = onOpenInviteDialog,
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

            if (pendingInvitations.isNotEmpty()) {
                Text(
                    text = "Otrzymane wyzwania (${pendingInvitations.size})",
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
                                                onSelectMatch(match.id)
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
                                .clickable { onSelectMatch(match.id) },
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
    } else {
        // EKRAN 2: LOBBY
        val match = activeMatch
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
                                    onClick = { scope.launch { duelRepository.rejectMatch(match.id); onLeaveLobby() } }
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
                val myState = match.players[currentUserId]
                val isReady = myState?.ready == true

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

            TextButton(onClick = onLeaveLobby) {
                Text("Opuść lobby")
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
