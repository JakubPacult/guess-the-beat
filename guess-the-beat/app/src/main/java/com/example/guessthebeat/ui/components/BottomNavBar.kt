package com.example.guessthebeat

import android.annotation.SuppressLint
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.guessthebeat.data.firebase.DuelRepository
import com.example.guessthebeat.data.firebase.FriendsRepository
import java.io.File

@Composable
fun BottomNavBar(
    viewModel: GameViewModel,
    musicPlayer: MusicPlayer,
    userProfile: UserProfile? = null
) {
    val context = LocalContext.current
    val authRepository = remember { AuthRepository() }
    val friendsRepository = remember { FriendsRepository() }
    val duelRepository = remember { DuelRepository() }
    val currentScreen = viewModel.currentScreen
    val baseBg = MaterialTheme.colorScheme.background

    val isLoggedIn = authRepository.currentUserId != null
    val navTitle = if (isLoggedIn) "Profil" else "Logowanie"
    val localAvatarFile = remember(isLoggedIn) { File(context.filesDir, "profile_avatar.jpg") }
    val avatarId = userProfile?.avatarId ?: "default_beat"
    val avatarRes = remember(avatarId) { getAvatarDrawableRes(avatarId) }
    var showLoginRequiredDialog by remember { mutableStateOf(false) }
    var pendingRequestsCount by remember { mutableStateOf(0) }
    var pendingDuelCount by remember { mutableStateOf(0) }

    DisposableEffect(authRepository.currentUserId) {
        val uid = authRepository.currentUserId
        if (uid != null) {
            val regDuel = duelRepository.listenToPendingInvitations(uid) { matches ->
                if (matches.size > pendingDuelCount) {
                    showAppNotification(context, "⚔️ Nowe wyzwanie w Duel!", "Ktoś zaprosił Cię do pojedynku muzycznego!")
                }
                pendingDuelCount = matches.size
            }
            onDispose { regDuel.remove() }
        } else {
            onDispose {}
        }
    }

    LaunchedEffect(authRepository.currentUserId, currentScreen) {
        val uid = authRepository.currentUserId
        if (uid != null) {
            val incoming = friendsRepository.getIncomingRequests(uid)
            if (incoming.size > pendingRequestsCount) {
                showAppNotification(context, "👥 Nowe zaproszenie do znajomych!", "Masz nowe zaproszenie w zakładce Znajomi.")
            }
            pendingRequestsCount = incoming.size
        } else {
            pendingRequestsCount = 0
        }
    }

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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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

            // DUEL (Centralny, wyróżniony przycisk w kółku z płynną animacją kliknięcia i dymkiem powiadomienia)
            val isDuelSelected = currentScreen == "duel"
            val duelScale by animateFloatAsState(
                targetValue = if (isDuelSelected) 1.25f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "duelScale"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = {
                        if (isLoggedIn) {
                            viewModel.requestExit("duel")
                        } else {
                            showLoginRequiredDialog = true
                        }
                    })
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        modifier = Modifier
                            .size(46.dp)
                            .graphicsLayer(scaleX = duelScale, scaleY = duelScale),
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 8.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SportsEsports,
                                contentDescription = "Duel",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Duel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (pendingDuelCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .size(20.dp)
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-2).dp),
                        shadowElevation = 4.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (pendingDuelCount > 9) "9+" else "$pendingDuelCount",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Przycisk Znajomi
            NavItemBox(
                title = "Znajomi",
                icon = Icons.Default.Group,
                badgeCount = pendingRequestsCount,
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
    badgeCount: Int = 0,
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

    Box(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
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

        if (badgeCount > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = (-4).dp),
                shadowElevation = 4.dp
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else "$badgeCount",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
fun showAppNotification(context: android.content.Context, title: String, message: String) {
    val channelId = "guess_the_beat_channel"
    val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        val channel = android.app.NotificationChannel(
            channelId,
            "Guess The Beat Powiadomienia",
            android.app.NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Powiadomienia o pojedynkach i zaproszeniach"
        }
        notificationManager.createNotificationChannel(channel)
    }

    val builder = androidx.core.app.NotificationCompat.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(message)
        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)

    try {
        notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
    } catch (_: SecurityException) {
    }
}
