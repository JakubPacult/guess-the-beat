package com.example.guessthebeat

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private fun utcDayString(daysOffset: Int): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        add(Calendar.DAY_OF_YEAR, daysOffset)
    }
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(cal.time)
}

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    init {
        // Disable reCAPTCHA / App Verification during testing/development if Firebase Console is not configured for reCAPTCHA
        runCatching {
            auth.firebaseAuthSettings.setAppVerificationDisabledForTesting(true)
        }
    }

    val currentUserEmail: String?
        get() = auth.currentUser?.email

    val currentUserId: String?
        get() = auth.currentUser?.uid

    suspend fun login(email: String, password: String): Result<Unit> = runCatching {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun register(email: String, password: String): Result<Unit> = runCatching {
        auth.createUserWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun loginWithGoogle(context: Context): Result<Unit> = runCatching {
        val webClientIdResId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        val webClientId = if (webClientIdResId != 0) {
            context.getString(webClientIdResId)
        } else {
            // Fallback from google-services.json if resource hasn't been generated yet
            "782578499357-fbt5i81u7b3ilf99057j23qb7t68i8p1.apps.googleusercontent.com"
        }

        val activity = context.findActivity() ?: error("Brak kontekstu Activity dla logowania Google.")
        val credentialManager = CredentialManager.create(activity)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = try {
            credentialManager.getCredential(context = activity, request = request)
        } catch (e: GetCredentialCancellationException) {
            return@runCatching
        } catch (e: NoCredentialException) {
            error("Brak dostępnych kont Google na urządzeniu. Dodaj konto Google w ustawieniach telefonu/emulatora.")
        } catch (e: GetCredentialException) {
            error("Błąd pobierania konta Google (${e.type}): ${e.message}")
        }

        val credential = result.credential

        if (credential is androidx.credentials.CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            auth.signInWithCredential(firebaseCredential).await()
        } else {
            error("Nieobsługiwany typ poświadczeń Google.")
        }
    }

    fun logout() {
        auth.signOut()
    }
}

fun saveLocalSession(context: Context, uid: String, sessionId: String) {
    val prefs = context.getSharedPreferences("auth_session", Context.MODE_PRIVATE)
    prefs.edit().putString("active_session_$uid", sessionId).apply()
}

class UserRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun statsDoc(uid: String) = db.collection("stats").document(uid)

    suspend fun getOrCreateProfile(uid: String, email: String?): UserProfile = runCatching {
        val cleanEmail = email.orEmpty()
        val defaultNick = cleanEmail.substringBefore("@").take(16).ifBlank { "Gracz" }
        val ref = userDoc(uid)
        val snap = ref.get().await()

        if (snap.exists()) {
            snap.toObject(UserProfile::class.java)?.copy(
                uid = uid,
                email = cleanEmail.ifBlank { snap.getString("email").orEmpty() }
            ) ?: UserProfile(uid = uid, email = cleanEmail, nickname = defaultNick)
        } else {
            val newProfile = UserProfile(
                uid = uid,
                email = cleanEmail,
                nickname = defaultNick,
                avatarId = "default_beat",
                createdAt = Timestamp.now()
            )
            ref.set(newProfile).await()
            newProfile
        }
    }.getOrElse {
        UserProfile(uid = uid, email = email.orEmpty(), nickname = "Gracz")
    }

    suspend fun updateIdentity(uid: String, nickname: String, avatarId: String): Result<Unit> = runCatching {
        val cleanNick = nickname.trim().take(20).ifBlank { "Gracz" }
        val shared = mapOf(
            "uid" to uid,
            "nickname" to cleanNick,
            "avatarId" to avatarId
        )
        userDoc(uid).set(shared, SetOptions.merge()).await()
        statsDoc(uid).set(shared, SetOptions.merge()).await()
    }

    suspend fun updateSessionId(uid: String, sessionId: String): Result<Unit> = runCatching {
        userDoc(uid).set(mapOf("activeSessionId" to sessionId), SetOptions.merge()).await()
    }

    fun listenToSessionId(uid: String, context: Context, onSessionConflict: () -> Unit): com.google.firebase.firestore.ListenerRegistration {
        val prefs = context.getSharedPreferences("auth_session", Context.MODE_PRIVATE)
        val localSessionId = prefs.getString("active_session_$uid", null)

        return userDoc(uid).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                val remoteSessionId = snap.getString("activeSessionId")
                if (!remoteSessionId.isNullOrBlank() && !localSessionId.isNullOrBlank() && remoteSessionId != localSessionId) {
                    onSessionConflict()
                }
            }
        }
    }
}

class StatsRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun statsDoc(uid: String) = db.collection("stats").document(uid)

    suspend fun getStats(uid: String, fallbackNickname: String = "Gracz", fallbackAvatar: String = "default_beat"): PlayerStats =
        runCatching {
            val ref = statsDoc(uid)
            val snap = ref.get().await()

            if (snap.exists()) {
                snap.toObject(PlayerStats::class.java)?.copy(
                    uid = uid,
                    nickname = snap.getString("nickname")?.ifBlank { null } ?: fallbackNickname,
                    avatarId = snap.getString("avatarId")?.ifBlank { null } ?: fallbackAvatar
                ) ?: PlayerStats(uid = uid, nickname = fallbackNickname, avatarId = fallbackAvatar)
            } else {
                val initial = PlayerStats(
                    uid = uid,
                    nickname = fallbackNickname,
                    avatarId = fallbackAvatar
                )
                ref.set(initial).await()
                initial
            }
        }.getOrDefault(PlayerStats(uid = uid, nickname = fallbackNickname, avatarId = fallbackAvatar))

    suspend fun recordCompletedGame(
        uid: String,
        scoreEarned: Int,
        roundsPlayed: Int,
        correctGuessesInGame: Int,
        bestStreakInGame: Int,
        fastestGuessMs: Long,
        artistsInGame: List<String>,
        lat: Double? = null,
        lng: Double? = null,
        locationName: String? = null
    ): PlayerStats {
        val userSnap = runCatching { userDoc(uid).get().await() }.getOrNull()
        val nick = userSnap?.getString("nickname")?.ifBlank { null } ?: "Gracz"
        val avatar = userSnap?.getString("avatarId")?.ifBlank { null } ?: "default_beat"

        val todayStr = utcDayString(0)
        val yesterdayStr = utcDayString(-1)

        val ref = statsDoc(uid)

        return runCatching {
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val prev = snap.toObject(PlayerStats::class.java) ?: PlayerStats(
                    uid = uid,
                    nickname = nick,
                    avatarId = avatar
                )

                val newGamesPlayed = prev.gamesPlayed + 1
                val cleanScore = scoreEarned.coerceAtLeast(0)
                val newTotalScore = prev.totalScore + cleanScore
                val newAverageScore = if (newGamesPlayed > 0) {
                    newTotalScore.toDouble() / newGamesPlayed
                } else {
                    0.0
                }

                val newDailyStreak = when (prev.lastPlayedDate) {
                    todayStr -> prev.dailyStreak.coerceAtLeast(1)
                    yesterdayStr -> prev.dailyStreak + 1
                    else -> 1
                }

                val updatedArtists = prev.artistCounts.toMutableMap()
                artistsInGame.map { it.trim() }.filter { it.isNotEmpty() }.forEach { artist ->
                    val safeKey = artist.replace(".", "_")
                    updatedArtists[safeKey] = (updatedArtists[safeKey] ?: 0) + 1
                }
                val topArtist = updatedArtists.maxByOrNull { it.value }

                val newFastest = when {
                    fastestGuessMs <= 0L -> prev.fastestGuess
                    prev.fastestGuess <= 0L -> fastestGuessMs
                    else -> minOf(prev.fastestGuess, fastestGuessMs)
                }

                val isNewBestScore = cleanScore > prev.bestScore
                val shouldUpdateLocation = (isNewBestScore || prev.highScoreLat == null) && lat != null && lng != null

                val newLat = if (shouldUpdateLocation) lat else prev.highScoreLat
                val newLng = if (shouldUpdateLocation) lng else prev.highScoreLng
                val newLocName = if (shouldUpdateLocation) locationName else prev.highScoreLocationName
                val newLocDate = if (shouldUpdateLocation) todayStr else (prev.highScoreDate ?: if (prev.bestScore > 0) prev.lastPlayedDate else null)

                val updated = prev.copy(
                    uid = uid,
                    nickname = snap.getString("nickname")?.ifBlank { null } ?: nick,
                    avatarId = snap.getString("avatarId")?.ifBlank { null } ?: avatar,
                    bestScore = maxOf(prev.bestScore, cleanScore),
                    totalScore = newTotalScore,
                    averageScore = newAverageScore,
                    gamesPlayed = newGamesPlayed,
                    dailyStreak = newDailyStreak,
                    lastPlayedDate = todayStr,
                    totalRoundsPlayed = prev.totalRoundsPlayed + roundsPlayed.coerceAtLeast(0),
                    correctGuesses = prev.correctGuesses + correctGuessesInGame.coerceAtLeast(0),
                    bestCorrectStreak = maxOf(prev.bestCorrectStreak, bestStreakInGame),
                    fastestGuess = newFastest,
                    artistCounts = updatedArtists,
                    favoriteArtist = topArtist?.key.orEmpty(),
                    favoriteArtistCount = topArtist?.value ?: 0,
                    highScoreLat = newLat,
                    highScoreLng = newLng,
                    highScoreLocationName = newLocName,
                    highScoreDate = newLocDate
                )

                tx.set(ref, updated, SetOptions.merge())
                updated
            }.await()
        }.getOrElse {
            getStats(uid, nick, avatar)
        }
    }

    suspend fun updateHighScoreLocation(
        uid: String,
        lat: Double,
        lng: Double,
        locationName: String?
    ): Result<Unit> = runCatching {
        val todayStr = utcDayString(0)
        val data = mapOf(
            "highScoreLat" to lat,
            "highScoreLng" to lng,
            "highScoreLocationName" to locationName,
            "highScoreDate" to todayStr
        )
        statsDoc(uid).set(data, SetOptions.merge()).await()
    }
}