package com.example.guessthebeat.data.firebase

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

class DuelRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private fun matchDoc(matchId: String) = db.collection("duel_matches").document(matchId)

    suspend fun createMatch(
        hostUid: String,
        hostNick: String,
        guestUid: String,
        guestNick: String
    ): Result<String> = runCatching {
        val matchId = "${hostUid}_${guestUid}_${System.currentTimeMillis()}"
        val initialPlayers = mapOf(
            hostUid to DuelPlayerState(uid = hostUid, nickname = hostNick),
            guestUid to DuelPlayerState(uid = guestUid, nickname = guestNick)
        )

        val match = DuelMatch(
            id = matchId,
            hostUid = hostUid,
            hostNickname = hostNick,
            guestUid = guestUid,
            guestNickname = guestNick,
            status = "invited",
            players = initialPlayers,
            createdAt = System.currentTimeMillis()
        )

        matchDoc(matchId).set(match).await()
        matchId
    }

    fun listenToPendingInvitations(
        guestUid: String,
        onUpdate: (List<DuelMatch>) -> Unit
    ): ListenerRegistration {
        return db.collection("duel_matches")
            .whereEqualTo("guestUid", guestUid)
            .whereEqualTo("status", "invited")
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    val matches = snap.documents.mapNotNull { it.toObject(DuelMatch::class.java) }
                    onUpdate(matches)
                } else {
                    onUpdate(emptyList())
                }
            }
    }

    fun listenToActiveUserMatches(
        currentUid: String,
        onUpdate: (List<DuelMatch>) -> Unit
    ): ListenerRegistration {
        return db.collection("duel_matches")
            .whereEqualTo("guestUid", currentUid)
            .addSnapshotListener { guestSnap, _ ->
                val guestMatches = guestSnap?.documents?.mapNotNull { it.toObject(DuelMatch::class.java) } ?: emptyList()

                db.collection("duel_matches")
                    .whereEqualTo("hostUid", currentUid)
                    .addSnapshotListener { hostSnap, _ ->
                        val hostMatches = hostSnap?.documents?.mapNotNull { it.toObject(DuelMatch::class.java) } ?: emptyList()
                        val allMatches = (guestMatches + hostMatches)
                            .filter { it.status != "rejected" }
                            .distinctBy { it.id }
                            .sortedByDescending { it.createdAt }
                        onUpdate(allMatches)
                    }
            }
    }

    fun listenToSingleMatch(
        matchId: String,
        onUpdate: (DuelMatch?) -> Unit
    ): ListenerRegistration {
        return matchDoc(matchId).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                onUpdate(snap.toObject(DuelMatch::class.java))
            } else {
                onUpdate(null)
            }
        }
    }

    suspend fun acceptMatch(matchId: String): Result<Unit> = runCatching {
        matchDoc(matchId).update("status", "lobby").await()
    }

    suspend fun rejectMatch(matchId: String): Result<Unit> = runCatching {
        matchDoc(matchId).update("status", "rejected").await()
    }

    suspend fun updateMatchSettings(
        matchId: String,
        playlistId: Long,
        playlistName: String,
        totalRounds: Int
    ): Result<Unit> = runCatching {
        val data = mapOf(
            "playlistId" to playlistId,
            "playlistName" to playlistName,
            "totalRounds" to totalRounds.coerceIn(3, 10)
        )
        matchDoc(matchId).update(data).await()
    }

    suspend fun setPlayerReady(matchId: String, uid: String, isReady: Boolean): Result<Unit> = runCatching {
        matchDoc(matchId).update("players.$uid.ready", isReady).await()
    }

    suspend fun startCountdownAndGame(
        matchId: String,
        trackIds: List<Long>,
        totalRounds: Int
    ): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val data = mapOf(
            "status" to "playing",
            "phase" to "guess",
            "currentRound" to 0,
            "totalRounds" to totalRounds.coerceIn(3, minOf(10, trackIds.size)),
            "trackIds" to trackIds,
            "phaseStartTime" to now,
            "phaseEndTime" to (now + 15000L),
            "history" to emptyList<DuelRoundHistory>()
        )
        matchDoc(matchId).update(data).await()
    }

    suspend fun submitAnswer(
        matchId: String,
        uid: String,
        round: Int,
        isCorrect: Boolean,
        guessTitle: String,
        earnedPoints: Int,
        currentScore: Int
    ): Result<Unit> = runCatching {
        val data = mapOf(
            "players.$uid.answeredRound" to round,
            "players.$uid.lastGuessCorrect" to isCorrect,
            "players.$uid.lastGuessTitle" to guessTitle,
            "players.$uid.roundScore" to earnedPoints,
            "players.$uid.score" to (currentScore + earnedPoints)
        )
        matchDoc(matchId).update(data).await()
    }

    suspend fun addRoundHistory(matchId: String, historyItem: DuelRoundHistory): Result<Unit> = runCatching {
        val snap = matchDoc(matchId).get().await()
        val match = snap.toObject(DuelMatch::class.java)
        val currentHistory = match?.history ?: emptyList()
        if (currentHistory.none { it.roundNumber == historyItem.roundNumber }) {
            val updatedHistory = currentHistory + historyItem
            matchDoc(matchId).update("history", updatedHistory).await()
        }
    }

    suspend fun updatePhase(
        matchId: String,
        newPhase: String,
        newRound: Int,
        durationMs: Long
    ): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val data = mapOf(
            "phase" to newPhase,
            "currentRound" to newRound,
            "phaseStartTime" to now,
            "phaseEndTime" to (now + durationMs)
        )
        matchDoc(matchId).update(data).await()
    }

    suspend fun finishMatch(matchId: String): Result<Unit> = runCatching {
        matchDoc(matchId).update("status", "finished").await()
    }

    suspend fun getFriendMatchRecords(currentUid: String, friendUids: List<String>): Map<String, Pair<Int, Int>> = runCatching {
        if (friendUids.isEmpty()) return emptyMap()

        val records = mutableMapOf<String, Pair<Int, Int>>()
        for (fUid in friendUids) {
            records[fUid] = 0 to 0
        }

        val snap = db.collection("duel_matches")
            .whereEqualTo("status", "finished")
            .get()
            .await()

        for (doc in snap.documents) {
            val match = doc.toObject(DuelMatch::class.java) ?: continue
            val host = match.hostUid
            val guest = match.guestUid

            if (host == currentUid && friendUids.contains(guest)) {
                val myScore = match.players[currentUid]?.score ?: 0
                val friendScore = match.players[guest]?.score ?: 0
                val prev = records[guest] ?: (0 to 0)
                if (myScore > friendScore) records[guest] = (prev.first + 1) to prev.second
                else if (myScore < friendScore) records[guest] = prev.first to (prev.second + 1)
            } else if (guest == currentUid && friendUids.contains(host)) {
                val myScore = match.players[currentUid]?.score ?: 0
                val friendScore = match.players[host]?.score ?: 0
                val prev = records[host] ?: (0 to 0)
                if (myScore > friendScore) records[host] = (prev.first + 1) to prev.second
                else if (myScore < friendScore) records[host] = prev.first to (prev.second + 1)
            }
        }
        records
    }.getOrDefault(emptyMap())
}
