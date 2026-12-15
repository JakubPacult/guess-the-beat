package com.example.guessthebeat.ui.screens.duel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.data.firebase.DuelMatch
import com.example.guessthebeat.getAvatarDrawableRes

@Composable
fun DuelSummaryContent(
    currentUserId: String?,
    userProfile: UserProfile?,
    userFriends: List<PlayerStats>,
    activeMatch: DuelMatch,
    onBackToLobby: () -> Unit
) {
    var showRoundsHistory by remember { mutableStateOf(false) }

    val isHost = activeMatch.hostUid == currentUserId
    val myState = activeMatch.players[currentUserId]
    val opponentUid = if (isHost) activeMatch.guestUid else activeMatch.hostUid
    val opponentState = activeMatch.players[opponentUid]
    val myScore = myState?.score ?: 0
    val opponentScore = opponentState?.score ?: 0
    val opponentNick = opponentState?.nickname ?: "Rywal"

    val (winnerText, winnerColor) = when {
        myScore > opponentScore -> "🏆 Wygrywasz Pojedynek!" to Color(0xFFFFD700)
        myScore < opponentScore -> "🥈 Zwyciężył $opponentNick" to MaterialTheme.colorScheme.secondary
        else -> "🤝 Remis!" to MaterialTheme.colorScheme.primary
    }

    val isWinner = myScore > opponentScore

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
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
                Text("Końcowy wynik z ${activeMatch.totalRounds} rund:", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)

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
            Text(if (showRoundsHistory) "Ukryj szczegóły rund" else "📊 Pokaż szczegóły rozegranych rund (${activeMatch.history.size})")
        }

        AnimatedVisibility(visible = showRoundsHistory) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeMatch.history.isEmpty()) {
                    Text("Brak zapisanej historii rund.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    activeMatch.history.forEach { item ->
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
                                    Text("Ty: ${if (item.hostCorrect) "✅ +${item.hostPoints} pkt" else "❌"}", fontSize = 13.sp)
                                    Text("Rywal: ${if (item.guestCorrect) "✅ +${item.guestPoints} pkt" else "❌"}", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onBackToLobby,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Powrót do lobby", fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
