package com.example.guessthebeat.ui.screens.duel

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.guessthebeat.MusicPlayer
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.SongSuggestion
import com.example.guessthebeat.data.firebase.DuelMatch
import com.example.guessthebeat.data.firebase.DuelRepository
import com.example.guessthebeat.getAvatarDrawableRes
import kotlinx.coroutines.launch

@Composable
fun DuelGameContent(
    currentUserId: String?,
    userAvatarId: String,
    opponentAvatarId: String,
    activeMatch: DuelMatch,
    currentRound: Int,
    phase: String,
    currentPointsPool: Int,
    roundTimeProgress: Float,
    revealTimeProgress: Float,
    currentSongTitle: String,
    currentSongArtist: String,
    currentCoverUrl: String,
    musicPlayer: MusicPlayer,
    duelRepository: DuelRepository
) {
    val scope = rememberCoroutineScope()
    val isHost = activeMatch.hostUid == currentUserId
    val myState = activeMatch.players[currentUserId]
    val opponentUid = if (isHost) activeMatch.guestUid else activeMatch.hostUid
    val opponentState = activeMatch.players[opponentUid]

    var userGuess by remember(currentRound, phase) { mutableStateOf("") }
    var suggestions by remember(currentRound, phase) { mutableStateOf<List<SongSuggestion>>(emptyList()) }
    var hasAnsweredCurrentRound by remember(currentRound, phase) { mutableStateOf(false) }
    var guessFeedback by remember(currentRound, phase) { mutableStateOf<String?>(null) }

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
                avatarId = userAvatarId,
                isPrimary = true
            )

            Text("Runda ${currentRound + 1}/${activeMatch.totalRounds}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)

            PlayerHeaderChip(
                nickname = opponentState?.nickname ?: "Rywal",
                score = opponentState?.score ?: 0,
                avatarId = opponentAvatarId,
                isPrimary = false
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (phase == "guess") {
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

                    LinearProgressIndicator(
                        progress = { roundTimeProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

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
                                                        matchId = activeMatch.id,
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
        } else if (phase == "reveal") {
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

@Composable
private fun PlayerHeaderChip(
    nickname: String,
    score: Int,
    avatarId: String,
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
