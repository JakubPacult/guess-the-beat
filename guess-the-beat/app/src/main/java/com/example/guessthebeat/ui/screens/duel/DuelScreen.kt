package com.example.guessthebeat.ui.screens.duel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.example.guessthebeat.MusicPlayer
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.data.firebase.DuelMatch
import com.example.guessthebeat.data.firebase.DuelRepository
import com.example.guessthebeat.data.firebase.DuelRoundHistory
import com.example.guessthebeat.data.firebase.FriendsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    var currentSongTitle by remember { mutableStateOf("") }
    var currentSongArtist by remember { mutableStateOf("") }
    var currentCoverUrl by remember { mutableStateOf("") }

    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(activeMatch?.phase, activeMatch?.currentRound) {
        while (true) {
            currentTimeMs = System.currentTimeMillis()
            delay(50L)
        }
    }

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

    var roundStartLocalMs by remember(matchStatus, phase, currentRound) { mutableLongStateOf(System.currentTimeMillis()) }

    val localElapsedRoundMs = (currentTimeMs - roundStartLocalMs).coerceIn(0L, 15000L)
    val currentPointsPool = maxOf(0, 5000 - ((localElapsedRoundMs * 5000) / 15000L).toInt())
    val roundTimeProgress = (1.0f - (localElapsedRoundMs.toFloat() / 15000f)).coerceIn(0f, 1f)

    val revealElapsedMs = (currentTimeMs - roundStartLocalMs).coerceIn(0L, 5000L)
    val revealTimeProgress = (1.0f - (revealElapsedMs.toFloat() / 5000f)).coerceIn(0f, 1f)

    LaunchedEffect(matchStatus, phase, currentRound) {
        if (matchStatus == "playing" && phase == "guess" && trackIds.isNotEmpty() && currentRound in trackIds.indices) {
            val trackId = trackIds[currentRound]
            val res = musicPlayer.loadAndPlaySong(
                trackId = trackId,
                durationMillis = 15000L,
                onSongFinished = { musicPlayer.stop() },
                onNetworkError = { musicPlayer.stop() }
            )
            if (res != null) {
                currentSongTitle = res.first
                currentSongArtist = res.second
                currentCoverUrl = res.third
            }
        } else if (phase == "reveal" || matchStatus == "finished") {
            musicPlayer.stop()
        }
    }

    val isHost = activeMatch?.hostUid == currentUserId
    val players = activeMatch?.players ?: emptyMap()
    val hostPlayer = players[activeMatch?.hostUid]
    val guestPlayer = players[activeMatch?.guestUid]

    LaunchedEffect(matchStatus, phase, currentRound, players, localElapsedRoundMs) {
        if (isHost && matchStatus == "playing" && phase == "guess") {
            val hostAnswered = (hostPlayer?.answeredRound ?: -1) >= currentRound
            val guestAnswered = (guestPlayer?.answeredRound ?: -1) >= currentRound
            val timeExpired = localElapsedRoundMs >= 15000L

            if ((hostAnswered && guestAnswered) || timeExpired) {
                val isHostCorrect = (hostPlayer?.answeredRound == currentRound) && (hostPlayer.lastGuessCorrect)
                val hostPts = if (isHostCorrect) hostPlayer.roundScore else 0

                val isGuestCorrect = (guestPlayer?.answeredRound == currentRound) && (guestPlayer.lastGuessCorrect)
                val guestPts = if (isGuestCorrect) guestPlayer.roundScore else 0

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
            activeMatch == null || matchStatus == "rejected" || matchStatus == "invited" || matchStatus == "lobby" -> {
                DuelLobbyContent(
                    currentUserId = currentUserId,
                    userProfile = userProfile,
                    activeMatch = activeMatch,
                    matchStatus = matchStatus,
                    pendingInvitations = pendingInvitations,
                    activeMatchesList = activeMatchesList,
                    userFriends = userFriends,
                    musicPlayer = musicPlayer,
                    duelRepository = duelRepository,
                    onSelectMatch = { mid -> activeMatchId = mid },
                    onOpenInviteDialog = { showInviteDialog = true },
                    onNavigateToFriends = onNavigateToFriends,
                    onLeaveLobby = { activeMatchId = null; activeMatch = null }
                )
            }

            matchStatus == "playing" -> {
                val match = activeMatch!!
                val opponentUid = if (isHost) match.guestUid else match.hostUid
                val userAvatarId = userProfile?.avatarId ?: "default_beat"
                val opponentAvatarId = userFriends.find { it.uid == opponentUid }?.avatarId ?: "default_beat"

                DuelGameContent(
                    currentUserId = currentUserId,
                    userAvatarId = userAvatarId,
                    opponentAvatarId = opponentAvatarId,
                    activeMatch = match,
                    currentRound = currentRound,
                    phase = phase,
                    currentPointsPool = currentPointsPool,
                    roundTimeProgress = roundTimeProgress,
                    revealTimeProgress = revealTimeProgress,
                    currentSongTitle = currentSongTitle,
                    currentSongArtist = currentSongArtist,
                    currentCoverUrl = currentCoverUrl,
                    musicPlayer = musicPlayer,
                    duelRepository = duelRepository
                )
            }

            matchStatus == "finished" -> {
                val match = activeMatch!!
                DuelSummaryContent(
                    currentUserId = currentUserId,
                    userProfile = userProfile,
                    userFriends = userFriends,
                    activeMatch = match,
                    onBackToLobby = { activeMatchId = null; activeMatch = null }
                )
            }
        }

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
