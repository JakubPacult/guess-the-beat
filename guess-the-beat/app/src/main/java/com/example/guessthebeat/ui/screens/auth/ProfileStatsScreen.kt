package com.example.guessthebeat.ui.screens.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.guessthebeat.AvatarSelectorRow
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.PlayerStatsCard
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.avatarLabel
import com.example.guessthebeat.getAvatarDrawableRes
import java.io.File

@Composable
fun ProfileStatsScreen(
    isLoading: Boolean,
    errorMessage: String?,
    currentUserEmail: String?,
    profile: UserProfile?,
    stats: PlayerStats?,
    onSaveProfile: (String, String) -> Unit,
    onLogout: () -> Unit,
    onBackToMenu: () -> Unit
) {
    val context = LocalContext.current
    var nickname by remember(profile?.nickname, stats?.nickname) {
        mutableStateOf(profile?.nickname ?: stats?.nickname ?: "Gracz")
    }
    var selectedAvatar by remember(profile?.avatarId, stats?.avatarId) {
        mutableStateOf(profile?.avatarId ?: stats?.avatarId ?: "default_beat")
    }

    val localAvatarFile = remember { File(context.filesDir, "profile_avatar.jpg") }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    localAvatarFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                selectedAvatar = "local_image"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            shape = RoundedCornerShape(50.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (selectedAvatar == "local_image" && localAvatarFile.exists()) {
                    AsyncImage(
                        model = localAvatarFile,
                        contentDescription = "Awatar lokalny",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = getAvatarDrawableRes(selectedAvatar)),
                        contentDescription = "Awatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Profil i statystyki",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )

        if (currentUserEmail != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = currentUserEmail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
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
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Edycja profilu",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nick gracza") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Wybierz awatar: ${avatarLabel(selectedAvatar)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AvatarSelectorRow(
                    selectedAvatarId = selectedAvatar,
                    onSelectAvatar = { selectedAvatar = it },
                    onPickImage = { imagePickerLauncher.launch("image/*") }
                )

                Button(
                    onClick = { onSaveProfile(nickname, selectedAvatar) },
                    enabled = !isLoading && nickname.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Zapisz profil")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (stats != null) {
            PlayerStatsCard(stats = stats)
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (isLoading) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        OutlinedButton(
            onClick = onLogout,
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Wyloguj")
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(onClick = onBackToMenu) {
            Text("Powrót do menu")
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}
