package app.riynk.ryplay.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class MusicPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<Long>
)

object PlaylistRepository {
    private const val PREFERENCES = "ryplay_library"
    private const val PLAYLISTS_KEY = "playlists_json"

    fun load(context: Context): List<MusicPlaylist> {
        val raw = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(PLAYLISTS_KEY, null)
            ?: return emptyList()

        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").trim()
                    val name = item.optString("name").trim()
                    val ids = item.optJSONArray("trackIds") ?: JSONArray()
                    if (id.isBlank() || name.isBlank()) continue
                    val trackIds = buildList {
                        for (trackIndex in 0 until ids.length()) {
                            val trackId = ids.optLong(trackIndex, -1L)
                            if (trackId > 0L) add(trackId)
                        }
                    }.distinct()
                    add(MusicPlaylist(id = id, name = name, trackIds = trackIds))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, playlists: List<MusicPlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val trackIds = JSONArray()
            playlist.trackIds.distinct().forEach(trackIds::put)
            array.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("name", playlist.name)
                    .put("trackIds", trackIds)
            )
        }
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(PLAYLISTS_KEY, array.toString())
            .apply()
    }
}
