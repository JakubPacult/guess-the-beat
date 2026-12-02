package com.example.guessthebeat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class FavoritesManager(context: Context) {
    private val prefs = context.getSharedPreferences("favorites_prefs", Context.MODE_PRIVATE)

    fun getFavoritePlaylists(): List<DeezerPlaylist> {
        val jsonStr = prefs.getString("favorite_playlists", "[]") ?: "[]"
        val list = mutableListOf<DeezerPlaylist>()
        try {
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    DeezerPlaylist(
                        id = obj.getLong("id"),
                        name = obj.getString("name"),
                        description = obj.optString("description", ""),
                        imageUrl = obj.optString("imageUrl", "")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun saveFavoritePlaylists(playlists: List<DeezerPlaylist>) {
        val jsonArray = JSONArray()
        playlists.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("description", p.description)
                put("imageUrl", p.imageUrl)
            }
            jsonArray.put(obj)
        }
        prefs.edit().putString("favorite_playlists", jsonArray.toString()).apply()
    }

    fun toggleFavorite(playlist: DeezerPlaylist): List<DeezerPlaylist> {
        val current = getFavoritePlaylists().toMutableList()
        val existing = current.find { it.id == playlist.id }
        if (existing != null) {
            current.remove(existing)
        } else {
            current.add(playlist)
        }
        saveFavoritePlaylists(current)
        return current
    }

    fun isFavorite(playlistId: Long): Boolean {
        return getFavoritePlaylists().any { it.id == playlistId }
    }
}
