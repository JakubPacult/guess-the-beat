package com.example.guessthebeat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val AvailableAvatarIds = listOf(
    "default_beat",
    "headphones",
    "dj_neon"
)

fun avatarLabel(avatarId: String): String = when (avatarId) {
    "default_beat" -> "Beat"
    "headphones" -> "Słuchawki"
    "dj_neon" -> "DJ Neon"
    "local_image" -> "Własny plik"
    else -> avatarId
}

fun getAvatarDrawableRes(avatarId: String): Int = when (avatarId) {
    "headphones" -> R.drawable.headphones
    "dj_neon" -> R.drawable.dj_neon
    else -> R.drawable.default_beat
}

@Composable
fun AvatarSelectorRow(
    selectedAvatarId: String,
    onSelectAvatar: (String) -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AvailableAvatarIds.forEach { avatarId ->
            FilterChip(
                selected = selectedAvatarId == avatarId,
                onClick = { onSelectAvatar(avatarId) },
                label = { Text(avatarLabel(avatarId)) },
                shape = RoundedCornerShape(12.dp)
            )
        }
        FilterChip(
            selected = selectedAvatarId == "local_image",
            onClick = onPickImage,
            label = { Text("Z pliku...") },
            shape = RoundedCornerShape(12.dp),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        )
    }
}

@Composable
fun PlayerStatsCard(
    stats: PlayerStats,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Statystyki gracza",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatBox(
                    modifier = Modifier.weight(1f),
                    title = "Najlepszy wynik",
                    value = "${stats.bestScore}",
                    icon = Icons.Default.Star
                )
                StatBox(
                    modifier = Modifier.weight(1f),
                    title = "Średni wynik",
                    value = "%.1f".format(stats.averageScore),
                    icon = Icons.Default.Timeline
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatBox(
                    modifier = Modifier.weight(1f),
                    title = "Rozegrane gry",
                    value = "${stats.gamesPlayed}",
                    icon = Icons.Default.SportsEsports
                )
                StatBox(
                    modifier = Modifier.weight(1f),
                    title = "Dzienny streak",
                    value = "${stats.dailyStreak} dni",
                    icon = Icons.Default.LocalFireDepartment
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            StatRowItem(
                label = "Najlepsza seria trafień",
                value = "${stats.bestCorrectStreak}"
            )
            StatRowItem(
                label = "Poprawne odpowiedzi",
                value = "${stats.correctGuesses} / ${stats.totalRoundsPlayed}"
            )

            if (stats.fastestGuess > 0L) {
                StatRowItem(
                    label = "Najszybsza odpowiedź",
                    value = "${stats.fastestGuess} ms"
                )
            }

            if (stats.favoriteArtist.isNotBlank()) {
                StatRowItem(
                    label = "Ulubiony artysta",
                    value = "${stats.favoriteArtist} (${stats.favoriteArtistCount}x)"
                )
            }
        }
    }
}

@Composable
fun StatBox(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun StatRowItem(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
