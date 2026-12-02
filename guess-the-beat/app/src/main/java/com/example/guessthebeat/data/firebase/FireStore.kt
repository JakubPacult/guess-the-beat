package com.example.guessthebeat

import com.google.firebase.Timestamp

data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val nickname: String = "Gracz",
    val avatarId: String = "default_beat",
    val createdAt: Timestamp? = null
)

data class PlayerStats(
    // Pola współdzielone z kolekcją users
    val uid: String = "",
    val nickname: String = "Gracz",
    val avatarId: String = "default_beat",

    // Główne statystyki
    val bestScore: Int = 0,
    val totalScore: Long = 0L,
    val averageScore: Double = 0.0,
    val gamesPlayed: Int = 0,

    // Dzienny streak
    val dailyStreak: Int = 0,
    val lastPlayedDate: String = "",

    // Rozgrywka
    val totalRoundsPlayed: Int = 0,
    val correctGuesses: Int = 0,
    val bestCorrectStreak: Int = 0,
    val fastestGuess: Long = 0L,

    // Ulubiony artysta
    val artistCounts: Map<String, Int> = emptyMap(),
    val favoriteArtist: String = "",
    val favoriteArtistCount: Int = 0
)