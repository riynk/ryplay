package app.riynk.ryplay.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaStoreMusicRepository {
    suspend fun load(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        // Do not rely on IS_MUSIC: MediaProvider can leave this flag unset for
        // valid playable files (including some WAV/recording formats in Music/).
        // Duration is the reliable minimum guard against empty audio placeholders.
        val selection = "${MediaStore.Audio.Media.DURATION} > 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val result = mutableListOf<Track>()

        resolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val folderColumn = cursor.getColumnIndex(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.RELATIVE_PATH
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Audio.Media.DATA
                }
            )

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val albumId = cursor.getLong(albumIdColumn)
                val rawTitle = cursor.getString(titleColumn).orEmpty()
                val rawArtist = cursor.getString(artistColumn).orEmpty()
                val rawAlbum = cursor.getString(albumColumn).orEmpty()
                val duration = cursor.getLong(durationColumn).coerceAtLeast(0L)
                val rawFolder = if (folderColumn >= 0) cursor.getString(folderColumn).orEmpty() else ""

                // Keep the full directory path as the grouping key. Using only the
                // final folder name can merge unrelated folders with the same name.
                val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    rawFolder.trimEnd('/').ifBlank { "Music" }
                } else {
                    rawFolder.substringBeforeLast('/', "Music").ifBlank { "Music" }
                }

                val contentUri = ContentUris.withAppendedId(collection, id)
                val artworkUri = if (albumId > 0L) {
                    Uri.parse("content://media/external/audio/albumart/$albumId")
                } else {
                    null
                }

                result += Track(
                    id = id,
                    title = rawTitle.ifBlank { "Unknown title" },
                    artist = rawArtist.takeUnless { it.isBlank() || it == "<unknown>" } ?: "Unknown artist",
                    album = rawAlbum.takeUnless { it.isBlank() || it == "<unknown>" } ?: "Unknown album",
                    durationMs = duration,
                    contentUri = contentUri,
                    artworkUri = artworkUri,
                    folder = folder
                )
            }
        }

        result
    }
}
