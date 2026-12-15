package com.example.guessthebeat.data.firebase

data class DuelRoundHistory(
    val roundNumber: Int = 0,
    val songTitle: String = "",
    val songArtist: String = "",
    val coverUrl: String = "",
    val hostAnswer: String = "",
    val hostCorrect: Boolean = false,
    val hostPoints: Int = 0,
    val guestAnswer: String = "",
    val guestCorrect: Boolean = false,
    val guestPoints: Int = 0
)

data class DuelPlayerState(
    val uid: String = "",
    val nickname: String = "",
    val ready: Boolean = false,
    val score: Int = 0,
    val roundScore: Int = 0,
    val answeredRound: Int = -1,
    val lastGuessCorrect: Boolean = false,
    val lastGuessTitle: String = ""
)

data class DuelMatch(
    val id: String = "",
    val hostUid: String = "",
    val hostNickname: String = "",
    val guestUid: String = "",
    val guestNickname: String = "",
    val status: String = "invited", // "invited", "lobby", "countdown", "playing", "finished", "rejected"
    val playlistId: Long = 0L,
    val playlistName: String = "",
    val trackIds: List<Long> = emptyList(),
    val currentRound: Int = 0,
    val totalRounds: Int = 5,
    val phase: String = "guess", // "guess", "reveal"
    val phaseStartTime: Long = 0L,
    val phaseEndTime: Long = 0L,
    val players: Map<String, DuelPlayerState> = emptyMap(),
    val history: List<DuelRoundHistory> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)
