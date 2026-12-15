package com.example.guessthebeat.data.firebase

import com.example.guessthebeat.FriendRequest
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.UserProfile
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

class FriendsRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun statsDoc(uid: String) = db.collection("stats").document(uid)

    suspend fun sendFriendRequest(currentUid: String, currentNickname: String, query: String): Result<String> = runCatching {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) error("Wpisz nick lub UID znajomego.")
        if (trimmed == currentUid) error("Nie możesz dodać samego siebie do znajomych.")

        // 1. Znajdź targetUid i targetNick
        var targetUid: String? = null
        var targetNick = "Znajomy"

        val targetSnap = runCatching { userDoc(trimmed).get().await() }.getOrNull()
        if (targetSnap != null && targetSnap.exists()) {
            targetUid = trimmed
            targetNick = targetSnap.getString("nickname") ?: "Znajomy"
        } else {
            val querySnap = db.collection("users")
                .whereEqualTo("nickname", trimmed)
                .limit(1)
                .get()
                .await()

            if (!querySnap.isEmpty) {
                val doc = querySnap.documents[0]
                targetUid = doc.id
                targetNick = doc.getString("nickname") ?: "Znajomy"
            } else {
                val statsQuerySnap = db.collection("stats")
                    .whereEqualTo("nickname", trimmed)
                    .limit(1)
                    .get()
                    .await()

                if (!statsQuerySnap.isEmpty) {
                    val doc = statsQuerySnap.documents[0]
                    targetUid = doc.id
                    targetNick = doc.getString("nickname") ?: "Znajomy"
                }
            }
        }

        if (targetUid == null) error("Nie znaleziono gracza o podanym nicku lub UID.")
        if (targetUid == currentUid) error("Nie możesz dodać samego siebie do znajomych.")

        val currentUserSnap = userDoc(currentUid).get().await()
        val currentProfile = currentUserSnap.toObject(UserProfile::class.java) ?: UserProfile(uid = currentUid)

        val requestId = if (currentUid < targetUid) "${currentUid}_$targetUid" else "${targetUid}_$currentUid"
        
        // Sprawdź czy zaproszenie lub relacja już istnieje
        val reqSnap = db.collection("friend_requests").document(requestId).get().await()
        if (reqSnap.exists()) {
            val status = reqSnap.getString("status") ?: "pending"
            if (status == "pending") {
                error("Zaproszenie między Wami już oczekuje na akceptację.")
            } else if (status == "accepted") {
                error("Ten gracz jest już na Twojej liście znajomych.")
            }
        }

        val friendRequest = FriendRequest(
            id = requestId,
            senderUid = currentUid,
            senderNickname = currentNickname.ifBlank { "Gracz" },
            senderAvatarId = currentProfile.avatarId.ifBlank { "default_beat" },
            receiverUid = targetUid,
            receiverNickname = targetNick,
            status = "pending",
            createdAt = System.currentTimeMillis()
        )

        db.collection("friend_requests").document(requestId).set(friendRequest).await()
        "Wysłano zaproszenie do: $targetNick"
    }

    suspend fun getIncomingRequests(currentUid: String): List<FriendRequest> = runCatching {
        val snap = db.collection("friend_requests")
            .whereEqualTo("receiverUid", currentUid)
            .whereEqualTo("status", "pending")
            .get()
            .await()

        snap.documents.mapNotNull { it.toObject(FriendRequest::class.java) }
    }.getOrDefault(emptyList())

    suspend fun getSentRequests(currentUid: String): List<FriendRequest> = runCatching {
        val snap = db.collection("friend_requests")
            .whereEqualTo("senderUid", currentUid)
            .whereEqualTo("status", "pending")
            .get()
            .await()

        snap.documents.mapNotNull { it.toObject(FriendRequest::class.java) }
    }.getOrDefault(emptyList())

    suspend fun acceptRequest(request: FriendRequest): Result<Unit> = runCatching {
        // Zaktualizujemy status w friend_requests na "accepted"
        // Ponieważ obaj użytkownicy mają uprawnienia do update requestu, w którym biorą udział, działa to bezbłędnie dla obu stron!
        db.collection("friend_requests").document(request.id)
            .set(mapOf("status" to "accepted"), SetOptions.merge())
            .await()
    }

    suspend fun rejectRequest(requestId: String): Result<Unit> = runCatching {
        db.collection("friend_requests").document(requestId).delete().await()
    }

    suspend fun cancelSentRequest(requestId: String): Result<Unit> = runCatching {
        db.collection("friend_requests").document(requestId).delete().await()
    }

    suspend fun removeFriend(currentUid: String, friendUid: String): Result<Unit> = runCatching {
        val requestId = if (currentUid < friendUid) "${currentUid}_$friendUid" else "${friendUid}_$currentUid"
        db.collection("friend_requests").document(requestId).delete().await()
    }

    suspend fun getAcceptedFriendUids(currentUid: String): List<String> = runCatching {
        val uids = mutableListOf<String>()
        val sentSnap = db.collection("friend_requests")
            .whereEqualTo("senderUid", currentUid)
            .whereEqualTo("status", "accepted")
            .get()
            .await()
        for (doc in sentSnap.documents) {
            val receiver = doc.getString("receiverUid")
            if (!receiver.isNullOrBlank()) uids.add(receiver)
        }

        val recvSnap = db.collection("friend_requests")
            .whereEqualTo("receiverUid", currentUid)
            .whereEqualTo("status", "accepted")
            .get()
            .await()
        for (doc in recvSnap.documents) {
            val sender = doc.getString("senderUid")
            if (!sender.isNullOrBlank()) uids.add(sender)
        }
        uids.distinct()
    }.getOrDefault(emptyList())

    suspend fun getFriendsStats(uids: List<String>): List<PlayerStats> = getUsersStats(uids)

    suspend fun getFriendsStatsForUser(currentUid: String): List<PlayerStats> {
        val acceptedUids = getAcceptedFriendUids(currentUid)
        return getUsersStats(acceptedUids)
    }

    suspend fun getUsersStats(uids: List<String>): List<PlayerStats> {
        if (uids.isEmpty()) return emptyList()

        return runCatching {
            val statsList = mutableListOf<PlayerStats>()
            for (chunk in uids.chunked(10)) {
                val snap = db.collection("stats")
                    .whereIn("uid", chunk)
                    .get()
                    .await()

                for (doc in snap.documents) {
                    val stat = doc.toObject(PlayerStats::class.java)
                    if (stat != null) {
                        statsList.add(stat)
                    }
                }
            }
            statsList
        }.getOrDefault(emptyList())
    }
}
