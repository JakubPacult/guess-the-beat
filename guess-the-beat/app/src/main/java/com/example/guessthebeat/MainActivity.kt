package com.example.guessthebeat

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.guessthebeat.ui.screens.auth.LoginScreen
import com.example.guessthebeat.ui.screens.auth.ProfileStatsScreen
import com.example.guessthebeat.ui.screens.duel.DuelScreen
import com.example.guessthebeat.ui.screens.friends.FriendsScreen
import com.example.guessthebeat.ui.screens.game.GameScreen
import com.example.guessthebeat.ui.screens.map.MapScreen
import com.example.guessthebeat.ui.screens.menu.MainMenuScreen
import com.example.guessthebeat.ui.theme.GuessTheBeatTheme
import com.example.guessthebeat.ui.theme.NeonBlue
import kotlinx.coroutines.launch

import org.osmdroid.config.Configuration

class MainActivity : FragmentActivity() {
    private val musicPlayer = MusicPlayer()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = "Mozilla/5.0 (Android Mobile App; GuessTheBeat/1.21)"

        setContent {
            GuessTheBeatTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF050505)
                ) {
                    MainContainer(musicPlayer = musicPlayer)
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        musicPlayer.stop()
    }
}

@Composable
fun MainContainer(
    musicPlayer: MusicPlayer,
    viewModel: GameViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val userRepository = remember { UserRepository() }
    val statsRepository = remember { StatsRepository() }
    val biometricAuthManager = remember(context) { BiometricAuthManager(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var currentUserId by remember { mutableStateOf(authRepository.currentUserId) }
    var currentUserEmail by remember { mutableStateOf(authRepository.currentUserEmail) }
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    var playerStats by remember { mutableStateOf<PlayerStats?>(null) }

    suspend fun refreshAccountData(uid: String, email: String?) {
        val profile = userRepository.getOrCreateProfile(uid, email)
        val stats = statsRepository.getStats(
            uid = uid,
            fallbackNickname = profile.nickname,
            fallbackAvatar = profile.avatarId
        )
        userProfile = profile
        playerStats = stats
    }

    suspend fun registerNewSession(uid: String) {
        val sessionId = java.util.UUID.randomUUID().toString()
        saveLocalSession(context, uid, sessionId)
        userRepository.updateSessionId(uid, sessionId)
    }

    var showSessionConflictDialog by remember { mutableStateOf(false) }

    DisposableEffect(currentUserId) {
        val uid = currentUserId
        if (uid != null) {
            val reg = userRepository.listenToSessionId(uid, context) {
                showSessionConflictDialog = true
            }
            onDispose { reg.remove() }
        } else {
            onDispose {}
        }
    }

    if (showSessionConflictDialog) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Zalogowano na innym urządzeniu") },
            text = { Text("Twoje konto zostało zalogowane na innym urządzeniu. Zostałeś wylogowany z tej sesji.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSessionConflictDialog = false
                        authRepository.logout()
                        currentUserId = null
                        userProfile = null
                        playerStats = null
                        viewModel.currentScreen = "login"
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    LaunchedEffect(currentUserId) {
        val uid = currentUserId
        if (uid != null) {
            refreshAccountData(uid, authRepository.currentUserEmail ?: currentUserEmail)
        } else {
            userProfile = null
            playerStats = null
        }
    }

    Scaffold(
        bottomBar = {
            BottomNavBar(viewModel = viewModel, musicPlayer = musicPlayer, userProfile = userProfile)
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding()
                )
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {


            when {
                viewModel.currentScreen == "login" -> {
                    if (currentUserId == null) {
                        LoginScreen(
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            isBiometricAvailable = biometricAuthManager.isBiometricAvailable(),
                            onLogin = { email, password ->
                                scope.launch {
                                    isLoading = true
                                    errorMessage = null
                                    authRepository.login(email, password)
                                        .onSuccess {
                                            biometricAuthManager.saveCredentials(email, password)
                                            currentUserId = authRepository.currentUserId
                                            currentUserEmail = authRepository.currentUserEmail
                                            currentUserId?.let {
                                                refreshAccountData(it, currentUserEmail)
                                                registerNewSession(it)
                                            }
                                            viewModel.currentScreen = "menu"
                                        }
                                        .onFailure { e ->
                                            val msg = e.localizedMessage ?: e.message ?: "Błąd logowania"
                                            errorMessage = when {
                                                msg.contains("CONFIGURATION_NOT_FOUND") ->
                                                    "Błąd konfiguracji Firebase (CONFIGURATION_NOT_FOUND). Wyłącz reCAPTCHA w Firebase Console (Authentication -> Settings -> User actions) lub dodaj plik google-services.json."
                                                msg.contains("INVALID_LOGIN_CREDENTIALS") || msg.contains("user-not-found") || msg.contains("wrong-password") ->
                                                    "Nieprawidłowy e-mail lub hasło."
                                                msg.contains("email-already-in-use") ->
                                                    "Konto o podanym adresie e-mail już istnieje."
                                                else -> msg
                                            }
                                        }
                                    isLoading = false
                                }
                            },
                            onRegister = { email, password, nickname ->
                                scope.launch {
                                    isLoading = true
                                    errorMessage = null
                                    authRepository.register(email, password)
                                        .onSuccess {
                                            biometricAuthManager.saveCredentials(email, password)
                                            currentUserId = authRepository.currentUserId
                                            currentUserEmail = authRepository.currentUserEmail
                                            currentUserId?.let { uid ->
                                                refreshAccountData(uid, currentUserEmail)
                                                registerNewSession(uid)
                                                if (nickname.isNotBlank()) {
                                                    userRepository.updateIdentity(uid, nickname, userProfile?.avatarId ?: "default_beat")
                                                    refreshAccountData(uid, currentUserEmail)
                                                }
                                            }
                                            viewModel.currentScreen = "menu"
                                        }
                                        .onFailure { e ->
                                            val msg = e.localizedMessage ?: e.message ?: "Błąd rejestracji"
                                            errorMessage = when {
                                                msg.contains("CONFIGURATION_NOT_FOUND") ->
                                                    "Błąd konfiguracji Firebase (CONFIGURATION_NOT_FOUND). Wyłącz reCAPTCHA w Firebase Console (Authentication -> Settings -> User actions) lub dodaj plik google-services.json."
                                                msg.contains("email-already-in-use") ->
                                                    "Konto o podanym adresie e-mail już istnieje."
                                                msg.contains("weak-password") ->
                                                    "Hasło jest zbyt słabe (wymagane min. 6 znaków)."
                                                else -> msg
                                            }
                                        }
                                    isLoading = false
                                }
                            },
                            onGoogleLogin = {
                                scope.launch {
                                    isLoading = true
                                    errorMessage = null
                                    authRepository.loginWithGoogle(context)
                                        .onSuccess {
                                            currentUserId = authRepository.currentUserId
                                            currentUserEmail = authRepository.currentUserEmail
                                            currentUserId?.let {
                                                refreshAccountData(it, currentUserEmail)
                                                registerNewSession(it)
                                            }
                                            viewModel.currentScreen = "menu"
                                        }
                                        .onFailure { e ->
                                            errorMessage = e.localizedMessage ?: e.message ?: "Błąd logowania Google"
                                        }
                                    isLoading = false
                                }
                            },
                            onBiometricLogin = {
                                val activity = context.findFragmentActivity()
                                if (activity == null) {
                                    errorMessage = "Brak okna dla logowania biometrycznego."
                                } else {
                                    errorMessage = null
                                    biometricAuthManager.showBiometricPrompt(
                                        activity = activity,
                                        onSuccess = {
                                            scope.launch {
                                                isLoading = true
                                                if (authRepository.currentUserId != null) {
                                                    currentUserId = authRepository.currentUserId
                                                    currentUserEmail = authRepository.currentUserEmail
                                                    currentUserId?.let {
                                                        refreshAccountData(it, currentUserEmail)
                                                        registerNewSession(it)
                                                    }
                                                    viewModel.currentScreen = "menu"
                                                } else {
                                                    val saved = biometricAuthManager.getSavedCredentials()
                                                    if (saved != null) {
                                                        authRepository.login(saved.first, saved.second)
                                                            .onSuccess {
                                                                currentUserId = authRepository.currentUserId
                                                                currentUserEmail = authRepository.currentUserEmail
                                                                currentUserId?.let {
                                                                    refreshAccountData(it, currentUserEmail)
                                                                    registerNewSession(it)
                                                                }
                                                                viewModel.currentScreen = "menu"
                                                            }
                                                            .onFailure { e ->
                                                                errorMessage = "Błąd automatycznego logowania: ${e.localizedMessage}"
                                                            }
                                                    } else {
                                                        errorMessage = "Zaloguj się najpierw e-mailem i hasłem, aby aktywować biometrię."
                                                    }
                                                }
                                                isLoading = false
                                            }
                                        },
                                        onError = { err ->
                                            errorMessage = err
                                        }
                                    )
                                }
                            },
                            onBackToMenu = {
                                errorMessage = null
                                viewModel.currentScreen = "menu"
                            }
                        )
                    } else {
                        ProfileStatsScreen(
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            currentUserEmail = currentUserEmail,
                            profile = userProfile,
                            stats = playerStats,
                            onSaveProfile = { newNick, newAvatar ->
                                val uid = currentUserId ?: return@ProfileStatsScreen
                                scope.launch {
                                    isLoading = true
                                    errorMessage = null
                                    userRepository.updateIdentity(uid, newNick, newAvatar)
                                        .onSuccess {
                                            val trimmed = newNick.trim().take(20).ifBlank { "Gracz" }
                                            userProfile = userProfile?.copy(nickname = trimmed, avatarId = newAvatar)
                                            playerStats = playerStats?.copy(nickname = trimmed, avatarId = newAvatar)
                                        }
                                        .onFailure { e ->
                                            errorMessage = e.localizedMessage ?: "Nie udało się zapisać profilu"
                                        }
                                    isLoading = false
                                }
                            },
                            onLogout = {
                                authRepository.logout()
                                currentUserId = null
                                currentUserEmail = null
                                userProfile = null
                                playerStats = null
                                errorMessage = null
                            },
                            onBackToMenu = {
                                errorMessage = null
                                viewModel.currentScreen = "menu"
                            }
                        )
                    }
                }

                viewModel.currentScreen == "map" -> {
                    MapScreen(
                        currentUserId = currentUserId,
                        userProfile = userProfile,
                        onBackToMenu = {
                            viewModel.currentScreen = "menu"
                        }
                    )
                }

                viewModel.currentScreen == "friends" -> {
                    FriendsScreen(
                        currentUid = currentUserId,
                        userProfile = userProfile,
                        onNavigateToMap = {
                            viewModel.currentScreen = "map"
                        }
                    )
                }

                viewModel.currentScreen == "duel" -> {
                    DuelScreen(
                        currentUserId = currentUserId,
                        userProfile = userProfile,
                        musicPlayer = musicPlayer,
                        onNavigateToFriends = {
                            viewModel.currentScreen = "friends"
                        }
                    )
                }

                viewModel.selectedPlaylist == null -> {
                    MainMenuScreen(
                        viewModel = viewModel,
                        musicPlayer = musicPlayer,
                        currentUserId = currentUserId,
                        userProfile = userProfile
                    )
                }

                else -> {
                    GameScreen(musicPlayer = musicPlayer, viewModel = viewModel)
                }
            }

            Spacer(modifier = Modifier.height(90.dp))
        }
    }
}