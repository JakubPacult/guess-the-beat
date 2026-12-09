package com.example.guessthebeat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File

@Composable
fun BottomNavBar(
    viewModel: GameViewModel,
    musicPlayer: MusicPlayer,
    userProfile: UserProfile? = null
) {
    val context = LocalContext.current
    val authRepository = remember { AuthRepository() }
    val currentScreen = viewModel.currentScreen
    val baseBg = MaterialTheme.colorScheme.background

    val isLoggedIn = authRepository.currentUserId != null
    val navTitle = if (isLoggedIn) "Profil" else "Logowanie"
    val localAvatarFile = remember(isLoggedIn) { File(context.filesDir, "profile_avatar.jpg") }
    val avatarId = userProfile?.avatarId ?: "default_beat"
    val avatarRes = remember(avatarId) { getAvatarDrawableRes(avatarId) }
    var showLoginRequiredDialog by remember { mutableStateOf(false) }

    val navGradient = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.35f to baseBg.copy(alpha = 0.65f),
        0.75f to baseBg.copy(alpha = 0.92f),
        1.0f to baseBg
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(navGradient)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp, bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Przycisk Menu głównego
            NavItemBox(
                title = "Menu",
                icon = Icons.Default.Home,
                isSelected = currentScreen == "menu" && viewModel.selectedPlaylist == null,
                modifier = Modifier.weight(1f),
                onClick = {
                    viewModel.requestExit("menu")
                }
            )

            // Przycisk Mapa
            NavItemBox(
                title = "Mapa",
                icon = Icons.Default.Map,
                isSelected = currentScreen == "map",
                modifier = Modifier.weight(1f),
                onClick = {
                    if (isLoggedIn) {
                        viewModel.requestExit("map")
                    } else {
                        showLoginRequiredDialog = true
                    }
                }
            )

            // Przycisk Znajomi
            NavItemBox(
                title = "Znajomi",
                icon = Icons.Default.Group,
                isSelected = currentScreen == "friends",
                modifier = Modifier.weight(1f),
                onClick = {
                    if (isLoggedIn) {
                        viewModel.requestExit("friends")
                    } else {
                        showLoginRequiredDialog = true
                    }
                }
            )

            // Przycisk Logowania / Profilu
            NavItemBox(
                title = navTitle,
                icon = if (isLoggedIn && avatarId == "local_image" && localAvatarFile.exists()) null else if (isLoggedIn) null else Icons.Default.Person,
                avatarFile = if (isLoggedIn && avatarId == "local_image" && localAvatarFile.exists()) localAvatarFile else null,
                avatarRes = if (isLoggedIn && avatarId != "local_image") avatarRes else null,
                isSelected = currentScreen == "login",
                modifier = Modifier.weight(1f),
                onClick = {
                    viewModel.requestExit("login")
                }
            )
        }
    }

    // Okno dialogowe wymagające zalogowania przed wejściem
    if (showLoginRequiredDialog) {
        AlertDialog(
            onDismissRequest = { showLoginRequiredDialog = false },
            title = {
                Text(text = "Dostęp tylko dla zalogowanych")
            },
            text = {
                Text(text = "Ta funkcja jest dostępna tylko dla zalogowanych graczy. Zaloguj się, aby kontynuować!")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLoginRequiredDialog = false
                        viewModel.requestExit("login")
                    }
                ) {
                    Text("Zaloguj się", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLoginRequiredDialog = false }
                ) {
                    Text("Zamknij")
                }
            }
        )
    }

    // Okno dialogowe ostrzegające przed przerwaniem gry
    if (viewModel.showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissExit() },
            title = {
                Text(text = "Przerwać rozgrywkę?")
            },
            text = {
                Text(text = "Czy na pewno chcesz opuścić grę? Trwająca sesja zostanie utracona.")
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmExit(musicPlayer) }
                ) {
                    Text("Tak, opuść", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissExit() }
                ) {
                    Text("Anuluj")
                }
            }
        )
    }
}

@Composable
private fun NavItemBox(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    avatarFile: File? = null,
    avatarRes: Int? = null,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val iconTint = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    }

    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (avatarFile != null && avatarFile.exists()) {
            Surface(
                shape = CircleShape,
                modifier = Modifier.size(30.dp),
                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                AsyncImage(
                    model = avatarFile,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else if (avatarRes != null) {
            Surface(
                shape = CircleShape,
                modifier = Modifier.size(30.dp),
                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Image(
                    painter = painterResource(id = avatarRes),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                modifier = Modifier.size(30.dp),
                tint = iconTint
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = contentColor
        )
    }
}
