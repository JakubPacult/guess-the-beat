package com.example.guessthebeat

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

// WAŻNE: ID utworów w Deezer przekraczają już zakres Int (2 147 483 647),
// dlatego wszędzie używamy Long.
data class SongSuggestion(
    val id: Long,
    val title: String,
    val artist: String
)

data class ChartItem(
    val id: Long,
    val title: String,
    val imageUrl: String
)

class MusicPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var isPrepared = false
    private val handler = Handler(Looper.getMainLooper())

    private fun fetchJson(url: String): JSONObject = JSONObject(URL(url).readText())

    suspend fun searchPlaylists(query: String): List<DeezerPlaylist>? {
        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val jsonObject = fetchJson("https://api.deezer.com/search/playlist?q=$encodedQuery&limit=25")
                val data = jsonObject.getJSONArray("data")

                val results = mutableListOf<DeezerPlaylist>()
                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)
                    results.add(
                        DeezerPlaylist(
                            id = item.getLong("id"),
                            name = item.getString("title"),
                            description = if (item.has("description")) item.getString("description") else "Playlista z Deezer",
                            imageUrl = item.optString("picture_medium", "")
                        )
                    )
                }
                results
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Błąd sieci/wyszukiwania playlist: ${e.message}")
                null
            }
        }
    }

    suspend fun searchTracks(query: String): List<SongSuggestion> {
        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val jsonObject = fetchJson("https://api.deezer.com/search?q=$encodedQuery&order=RANKING&limit=15")
                val data = jsonObject.getJSONArray("data")

                val results = mutableListOf<SongSuggestion>()
                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)
                    val trackId = item.getLong("id") // było getInt -> przepełnienie dla nowych utworów
                    val title = item.getString("title")
                    val artist = item.getJSONObject("artist").getString("name")
                    results.add(SongSuggestion(trackId, title, artist))
                }
                results
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Błąd podpowiedzi utworów: ${e.message}")
                emptyList()
            }
        }
    }

    /**
     * Ładuje WSZYSTKIE utwory z playlisty (z paginacją).
     * Endpoint /playlist/{id} zwraca tylko pierwszą część utworów, a nowe
     * utwory są zwykle dopisywane na końcu playlisty - dlatego ich nie było.
     */
    suspend fun loadPlaylist(playlistId: Long): List<Long>? {
        return withContext(Dispatchers.IO) {
            val trackIds = LinkedHashSet<Long>()
            try {
                val pageSize = 100
                val maxTracks = 2000
                var index = 0
                while (index < maxTracks) {
                    val json = fetchJson("https://api.deezer.com/playlist/$playlistId/tracks?index=$index&limit=$pageSize")
                    val data = json.optJSONArray("data") ?: break
                    if (data.length() == 0) break

                    for (i in 0 until data.length()) {
                        val trackObj = data.optJSONObject(i) ?: continue
                        val id = trackObj.optLong("id", 0L)
                        if (id > 0L) trackIds.add(id)
                    }

                    if (!json.has("next")) break
                    index += pageSize
                }
                trackIds.toList()
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Błąd pobierania playlisty: ${e.message}")
                // Jeśli udało się pobrać część, użyj jej; jeśli nic - błąd sieci
                if (trackIds.isNotEmpty()) trackIds.toList() else null
            }
        }
    }

    suspend fun fetchChartPlaylists(): List<ChartItem> {
        return withContext(Dispatchers.IO) {
            try {
                val jsonObject = fetchJson("https://api.deezer.com/chart")
                val playlistsObj = jsonObject.optJSONObject("playlists") ?: return@withContext emptyList()
                val data = playlistsObj.optJSONArray("data") ?: return@withContext emptyList()
                val results = mutableListOf<ChartItem>()
                for (i in 0 until minOf(data.length(), 6)) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optLong("id", 0L)
                    val title = item.optString("title", "Playlista")
                    val imageUrl = item.optString("picture_medium", item.optString("cover_medium", ""))
                    if (id != 0L) {
                        results.add(ChartItem(id, title, imageUrl))
                    }
                }
                results
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Error fetching chart playlists: ${e.message}")
                emptyList()
            }
        }
    }

    suspend fun fetchChartArtists(): List<ChartItem> {
        return withContext(Dispatchers.IO) {
            try {
                val jsonObject = fetchJson("https://api.deezer.com/chart")
                val artistsObj = jsonObject.optJSONObject("artists") ?: return@withContext emptyList()
                val data = artistsObj.optJSONArray("data") ?: return@withContext emptyList()
                val results = mutableListOf<ChartItem>()
                for (i in 0 until minOf(data.length(), 6)) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optLong("id", 0L)
                    val name = item.optString("name", "Artysta")
                    val imageUrl = item.optString("picture_medium", item.optString("picture", ""))
                    if (id != 0L) {
                        results.add(ChartItem(id, name, imageUrl))
                    }
                }
                results
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Error fetching chart artists: ${e.message}")
                emptyList()
            }
        }
    }

    suspend fun fetchChartAlbums(): List<ChartItem> {
        return withContext(Dispatchers.IO) {
            try {
                val jsonObject = fetchJson("https://api.deezer.com/chart")
                val albumsObj = jsonObject.optJSONObject("albums") ?: return@withContext emptyList()
                val data = albumsObj.optJSONArray("data") ?: return@withContext emptyList()
                val results = mutableListOf<ChartItem>()
                for (i in 0 until minOf(data.length(), 6)) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optLong("id", 0L)
                    val title = item.optString("title", "Album")
                    val imageUrl = item.optString("cover_medium", item.optString("cover", ""))
                    if (id != 0L) {
                        results.add(ChartItem(id, title, imageUrl))
                    }
                }
                results
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Error fetching chart albums: ${e.message}")
                emptyList()
            }
        }
    }

    private fun fetchAlbumTrackIds(albumId: Long): List<Long> {
        // domyślny limit Deezera to 25 - zwiększamy, żeby nie ucinać dłuższych albumów
        val json = fetchJson("https://api.deezer.com/album/$albumId/tracks?limit=200")
        val data = json.optJSONArray("data") ?: json.optJSONObject("tracks")?.optJSONArray("data") ?: return emptyList()
        val ids = mutableListOf<Long>()
        for (i in 0 until data.length()) {
            val trackObj = data.optJSONObject(i) ?: continue
            val id = trackObj.optLong("id", 0L)
            if (id > 0L) ids.add(id)
        }
        return ids.distinct()
    }

    suspend fun loadAlbumTracks(albumId: Long): List<Long>? {
        return withContext(Dispatchers.IO) {
            try {
                fetchAlbumTrackIds(albumId)
            } catch (e: Exception) {
                Log.e("MusicPlayer", "Error loading album tracks: ${e.message}")
                null
            }
        }
    }

    private fun collectArtistTracks(
        data: JSONArray?,
        artistId: Long,
        artistName: String,
        out: MutableCollection<Long>
    ) {
        if (data == null) return
        for (i in 0 until data.length()) {
            val trackObj = data.optJSONObject(i) ?: continue
            val id = trackObj.optLong("id", 0L)
            val trackArtistObj = trackObj.optJSONObject("artist")
            val trackArtistId = trackArtistObj?.optLong("id", 0L) ?: 0L
            val trackArtistName = trackArtistObj?.optString("name", "") ?: ""

            if (isValidArtistTrack(id, trackArtistId, trackArtistName, artistId, artistName)) {
                out.add(id)
            }
        }
    }

    suspend fun loadArtistTracks(artistId: Long, artistName: String = ""): List<Long>? {
        return withContext(Dispatchers.IO) {
            val trackIds = LinkedHashSet<Long>()
            var hadError = false
            val encodedQuery = URLEncoder.encode(if (artistName.isNotBlank()) artistName else "$artistId", "UTF-8")

            // 1. NAJNOWSZE wydawnictwa artysty (sortowane po release_date malejąco).
            //    Samo order=RANKING faworyzuje stare hity, więc nowości trzeba dobrać osobno.
            try {
                val albumsJson = fetchJson("https://api.deezer.com/artist/$artistId/albums?limit=100")
                val albums = albumsJson.optJSONArray("data")
                if (albums != null) {
                    val list = mutableListOf<Pair<Long, String>>()
                    for (i in 0 until albums.length()) {
                        val a = albums.optJSONObject(i) ?: continue
                        val id = a.optLong("id", 0L)
                        if (id != 0L) list.add(id to a.optString("release_date", ""))
                    }
                    // format YYYY-MM-DD sortuje się poprawnie jako tekst
                    val newest = list.sortedByDescending { it.second }.take(8)
                    for ((albumId, _) in newest) {
                        try {
                            trackIds.addAll(fetchAlbumTrackIds(albumId))
                        } catch (e: Exception) {
                            Log.e("MusicPlayer", "Błąd albumu $albumId: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                hadError = true
                Log.e("MusicPlayer", "Błąd pobierania albumów artysty: ${e.message}")
            }

            // 2. Wyszukiwanie po artyście (popularne utwory), z paginacją do 100 wyników
            try {
                for (index in listOf(0, 50)) {
                    val searchJson = fetchJson(
                        "https://api.deezer.com/search?q=artist:%22$encodedQuery%22&order=RANKING&limit=50&index=$index"
                    )
                    val data = searchJson.optJSONArray("data")
                    if (data == null || data.length() == 0) break
                    collectArtistTracks(data, artistId, artistName, trackIds)
                }
            } catch (e: Exception) {
                hadError = true
                Log.e("MusicPlayer", "Błąd wyszukiwania utworów artysty: ${e.message}")
            }

            // 3. Za mało utworów -> zwykłe zapytanie po samej nazwie
            if (trackIds.size < 10 && artistName.isNotBlank()) {
                try {
                    val generalJson = fetchJson("https://api.deezer.com/search?q=$encodedQuery&order=RANKING&limit=50")
                    collectArtistTracks(generalJson.optJSONArray("data"), artistId, artistName, trackIds)
                } catch (e: Exception) {
                    hadError = true
                    Log.e("MusicPlayer", "Błąd ogólnego wyszukiwania: ${e.message}")
                }
            }

            // 4. Fallback do /artist/{id}/top
            if (trackIds.size < 5) {
                try {
                    val topJson = fetchJson("https://api.deezer.com/artist/$artistId/top?limit=50")
                    collectArtistTracks(topJson.optJSONArray("data"), artistId, artistName, trackIds)
                } catch (e: Exception) {
                    hadError = true
                    Log.e("MusicPlayer", "Błąd /top: ${e.message}")
                }
            }

            if (trackIds.isEmpty() && hadError) null else trackIds.toList().shuffled()
        }
    }

    private fun isValidArtistTrack(
        trackId: Long,
        trackArtistId: Long,
        trackArtistName: String,
        expectedArtistId: Long,
        expectedArtistName: String
    ): Boolean {
        if (trackId <= 0L) return false

        val lowerName = trackArtistName.lowercase()
        if (lowerName.contains("tribute") || lowerName.contains("cover") || lowerName.contains("karaoke") || lowerName.contains("tributo")) {
            return false
        }

        // Jeśli znamy ID artysty z obu stron - ono rozstrzyga (dokładniejsze niż nazwa)
        if (trackArtistId != 0L && expectedArtistId != 0L) {
            return trackArtistId == expectedArtistId
        }

        return expectedArtistName.isBlank() ||
                trackArtistName.equals(expectedArtistName, ignoreCase = true) ||
                trackArtistName.contains(expectedArtistName, ignoreCase = true) ||
                expectedArtistName.contains(trackArtistName, ignoreCase = true)
    }

    suspend fun testLoadSong(trackId: Long): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val jsonObject = fetchJson("https://api.deezer.com/track/$trackId?ts=${System.currentTimeMillis()}")
                val previewUrl = jsonObject.optString("preview", "")
                previewUrl.isNotEmpty()
            } catch (e: Exception) {
                false
            }
        }
    }

    private var currentPreviewUrl: String? = null
    private var currentDurationMillis: Long = 15000L
    private var currentOnSongFinished: (() -> Unit)? = null

    suspend fun loadAndPlaySong(
        trackId: Long,
        durationMillis: Long,
        onSongFinished: () -> Unit,
        onNetworkError: () -> Unit
    ): Triple<String, String, String>? {
        stop()
        currentDurationMillis = durationMillis
        currentOnSongFinished = onSongFinished
        return try {
            val jsonString = withContext(Dispatchers.IO) {
                URL("https://api.deezer.com/track/$trackId?ts=${System.currentTimeMillis()}").readText()
            }
            val jsonObject = JSONObject(jsonString)
            val previewUrl = jsonObject.optString("preview", "")

            if (previewUrl.isEmpty()) {
                return null
            }

            currentPreviewUrl = previewUrl
            val title = jsonObject.getString("title")
            val artist = jsonObject.getJSONObject("artist").getString("name")
            val album = jsonObject.getJSONObject("album")
            val coverUrl = album.optString("cover_medium", "")

            isPrepared = false
            val newPlayer = MediaPlayer().apply {
                setDataSource(previewUrl)
                setOnPreparedListener { player ->
                    isPrepared = true
                    player.start()
                    handler.postDelayed({
                        if (isPlaying) {
                            pause()
                            currentOnSongFinished?.invoke()
                        }
                    }, durationMillis)
                }
                setOnErrorListener { _, _, _ ->
                    isPrepared = false
                    onNetworkError()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = newPlayer
            Triple(title, artist, coverUrl)
        } catch (e: Exception) {
            Log.e("MusicPlayer", "Błąd odtwarzania/sieci: ${e.message}")
            isPrepared = false
            onNetworkError()
            null
        }
    }

    fun playSnippet(durationMillis: Long, onSongFinished: (() -> Unit)? = null) {
        val duration = if (durationMillis > 0L) durationMillis else currentDurationMillis
        if (onSongFinished != null) {
            currentOnSongFinished = onSongFinished
        }
        try {
            if (isPrepared && mediaPlayer != null) {
                handler.removeCallbacksAndMessages(null)
                mediaPlayer?.let { player ->
                    player.seekTo(0)
                    player.start()
                    handler.postDelayed({
                        if (player.isPlaying) {
                            player.pause()
                        }
                        currentOnSongFinished?.invoke()
                    }, duration)
                }
            } else if (currentPreviewUrl != null) {
                val url = currentPreviewUrl ?: return
                mediaPlayer?.release()
                isPrepared = false
                val newPlayer = MediaPlayer().apply {
                    setDataSource(url)
                    setOnPreparedListener { player ->
                        isPrepared = true
                        player.seekTo(0)
                        player.start()
                        handler.postDelayed({
                            if (player.isPlaying) {
                                player.pause()
                            }
                            currentOnSongFinished?.invoke()
                        }, duration)
                    }
                    prepareAsync()
                }
                mediaPlayer = newPlayer
            }
        } catch (e: Exception) {
            Log.e("MusicPlayer", "Błąd odtwarzania próbki: ${e.message}")
        }
    }

    fun pause() {
        try {
            if (!isPrepared) return
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (e: Exception) {
            Log.e("MusicPlayer", "Błąd pauzowania: ${e.message}")
        }
    }

    fun stop() {
        try {
            isPrepared = false
            handler.removeCallbacksAndMessages(null)
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) {
            Log.e("MusicPlayer", "Błąd zatrzymywania: ${e.message}")
        }
    }
}