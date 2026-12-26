package com.mygallery.offline.data

import android.content.Context
import java.io.IOException
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Theme choices supported by the gallery. */
enum class GalleryTheme {
    DARK,
    LIGHT,
    SYSTEM;

    companion object {
        internal fun fromStoredValue(value: String?): GalleryTheme =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

/** Stable identifiers for the album-sort choices persisted by [GalleryPreferencesRepository]. */
object GalleryAlbumSortIds {
    const val ALPHABETICAL_ASCENDING = "alphabetical_asc"
    const val ALPHABETICAL_DESCENDING = "alphabetical_desc"
    const val DATE_CREATED_NEWEST_FIRST = "created_newest"
    const val DATE_CREATED_OLDEST_FIRST = "created_oldest"
    const val LAST_UPDATED_NEWEST_FIRST = "updated_newest"
    const val LAST_UPDATED_OLDEST_FIRST = "updated_oldest"
    const val MANUAL = "manual"
}

/**
 * Reserved album identifiers used for the initial dock entries. Real album identifiers supplied
 * to the repository should use the same stable ID scheme used by the gallery's scanner.
 */
object GalleryAlbumIds {
    const val ALL_PHOTOS = "__all_photos__"
    const val CAMERA = "__camera__"
}

/**
 * User-configurable gallery settings. Album IDs in ordering and visibility collections are
 * scanner-provided stable IDs. New albums are hidden from Photos unless explicitly enabled;
 * Camera is shown by default.
 */
data class GalleryPrefs(
    val theme: GalleryTheme = GalleryTheme.SYSTEM,
    val columns: Int = DEFAULT_COLUMNS,
    val albumSortId: String = GalleryAlbumSortIds.MANUAL,
    val dockOrder: List<String> = DEFAULT_DOCK_ORDER,
    val manualMoreOrder: List<String> = emptyList(),
    val albumShowInPhotos: Map<String, Boolean> = mapOf(GalleryAlbumIds.CAMERA to true),
    val manuallyAddedOtherAlbumNames: List<String> = emptyList(),
    /** Folders taken out of Other Albums by hand, even though they sit outside DCIM and Pictures. */
    val removedOtherAlbumPaths: List<String> = emptyList(),
    val dynamicColors: Boolean = false,
    val useMetaDate: Boolean = true,
    /** Only the back-up folder pickers list them; the library never does. */
    val showHiddenFolders: Boolean = false,
) {
    /** Returns the effective setting, including the Camera-only default for previously unseen IDs. */
    fun isAlbumShownInPhotos(albumId: String): Boolean =
        albumShowInPhotos[albumId] ?: (albumId == GalleryAlbumIds.CAMERA)

    internal fun normalized(): GalleryPrefs {
        val cleanedDock = dockOrder
            .asSequence()
            .filter(String::isNotBlank)
            .distinct()
            .filterNot { it == GalleryAlbumIds.ALL_PHOTOS }
            .toList()
        val cleanedVisibility = albumShowInPhotos
            .filterKeys(String::isNotBlank)
            .toMap()
        val cleanedNames = manuallyAddedOtherAlbumNames
            .asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }
            .toList()

        return copy(
            columns = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS),
            albumSortId = albumSortId.ifBlank { GalleryAlbumSortIds.ALPHABETICAL_ASCENDING },
            dockOrder = listOf(GalleryAlbumIds.ALL_PHOTOS) + cleanedDock,
            manualMoreOrder = manualMoreOrder
                .asSequence()
                .filter(String::isNotBlank)
                .filterNot { it == GalleryAlbumIds.ALL_PHOTOS }
                .distinct()
                .toList(),
            albumShowInPhotos = cleanedVisibility,
            manuallyAddedOtherAlbumNames = cleanedNames,
        )
    }

    companion object {
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 8
        const val DEFAULT_COLUMNS = 4
        val DEFAULT_DOCK_ORDER: List<String> =
            listOf(GalleryAlbumIds.ALL_PHOTOS, GalleryAlbumIds.CAMERA)
    }
}

private val Context.galleryPreferencesDataStore by preferencesDataStore(
    name = "gallery_preferences",
)

/**
 * Preferences repository for offline gallery settings. Collect [preferences] from a ViewModel, for
 * example with `collectAsStateWithLifecycle()`. All writes are serialized through DataStore.
 */
class GalleryPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.galleryPreferencesDataStore

    /** Flow of the latest persisted settings, with defaults applied when a value is absent. */
    val preferences: Flow<GalleryPrefs> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(Preferences::toGalleryPrefs)

    /** Short alias for UI code that prefers a `prefs` property. */
    val prefs: Flow<GalleryPrefs>
        get() = preferences

    /** Atomically transform and persist the complete preference snapshot. */
    suspend fun update(transform: (GalleryPrefs) -> GalleryPrefs) {
        dataStore.edit { stored ->
            val updated = transform(stored.toGalleryPrefs()).normalized()
            stored.write(updated)
        }
    }

    suspend fun setTheme(theme: GalleryTheme) = update { it.copy(theme = theme) }

    suspend fun setDynamicColors(enabled: Boolean) = update { it.copy(dynamicColors = enabled) }

    suspend fun setUseMetaDate(enabled: Boolean) = update { it.copy(useMetaDate = enabled) }

    suspend fun setShowHiddenFolders(enabled: Boolean) = update { it.copy(showHiddenFolders = enabled) }

    /** Accepts the theme names `dark`, `light`, or `system`; unrecognized values use system. */
    suspend fun setTheme(theme: String) =
        setTheme(GalleryTheme.fromStoredValue(theme))

    suspend fun setColumns(columns: Int) =
        update { it.copy(columns = columns.coerceIn(GalleryPrefs.MIN_COLUMNS, GalleryPrefs.MAX_COLUMNS)) }

    /** Cycles through 3, 4, 5, 6, 7, 8, then back to 3. */
    suspend fun cycleColumns() = update {
        val next = if (it.columns >= GalleryPrefs.MAX_COLUMNS) {
            GalleryPrefs.MIN_COLUMNS
        } else {
            it.columns + 1
        }
        it.copy(columns = next)
    }

    suspend fun setAlbumSortId(sortId: String) = update { it.copy(albumSortId = sortId) }

    /** The All Photos sentinel is always retained at the start of the dock order. */
    suspend fun setDockOrder(albumIds: List<String>) = update { it.copy(dockOrder = albumIds.toList()) }

    suspend fun setManualMoreOrder(albumIds: List<String>) =
        update { it.copy(manualMoreOrder = albumIds.toList()) }

    suspend fun setAlbumShowInPhotos(albumId: String, show: Boolean) = update {
        it.copy(albumShowInPhotos = it.albumShowInPhotos + (albumId to show))
    }

    suspend fun setAlbumShowInPhotosFlags(flags: Map<String, Boolean>) =
        update { it.copy(albumShowInPhotos = flags.toMap()) }

    suspend fun setManuallyAddedOtherAlbumNames(names: List<String>) =
        update { it.copy(manuallyAddedOtherAlbumNames = names.toList()) }

    suspend fun moveToOtherAlbums(names: List<String>, folders: Set<String>) = update {
        it.copy(
            manuallyAddedOtherAlbumNames = it.manuallyAddedOtherAlbumNames + names,
            removedOtherAlbumPaths = it.removedOtherAlbumPaths.filterNot { path -> path in folders },
        )
    }

    suspend fun removeFromOtherAlbums(names: Set<String>, folders: List<String>) = update {
        it.copy(
            manuallyAddedOtherAlbumNames = it.manuallyAddedOtherAlbumNames.filterNot { name -> name in names },
            removedOtherAlbumPaths = (it.removedOtherAlbumPaths + folders).distinct(),
        )
    }

    suspend fun addAlbumToOtherAlbums(name: String) = update {
        it.copy(manuallyAddedOtherAlbumNames = it.manuallyAddedOtherAlbumNames + name)
    }

    suspend fun removeAlbumFromOtherAlbums(name: String) = update {
        it.copy(manuallyAddedOtherAlbumNames = it.manuallyAddedOtherAlbumNames.filterNot {
            existing -> existing.equals(name, ignoreCase = true)
        })
    }
}

private object GalleryPreferenceKeys {
    val theme = stringPreferencesKey("theme")
    val columns = intPreferencesKey("columns")
    val albumSortId = stringPreferencesKey("album_sort_id")
    val dockOrder = stringPreferencesKey("dock_order_json")
    val manualMoreOrder = stringPreferencesKey("manual_more_order_json")
    val albumShowInPhotos = stringPreferencesKey("album_show_in_photos_json")
    val manuallyAddedOtherAlbumNames = stringPreferencesKey("other_album_names_json")
    val removedOtherAlbumPaths = stringPreferencesKey("removed_other_album_paths_json")
    val dynamicColors = booleanPreferencesKey("dynamic_colors")
    val useMetaDate = booleanPreferencesKey("use_meta_date")
    val showHiddenFolders = booleanPreferencesKey("show_hidden_folders")
}

private fun Preferences.toGalleryPrefs(): GalleryPrefs {
    val defaults = GalleryPrefs()
    val storedVisibility = this[GalleryPreferenceKeys.albumShowInPhotos]
        ?.let(::decodeBooleanMap)
        ?: defaults.albumShowInPhotos

    return GalleryPrefs(
        theme = GalleryTheme.fromStoredValue(this[GalleryPreferenceKeys.theme]),
        columns = this[GalleryPreferenceKeys.columns] ?: GalleryPrefs.DEFAULT_COLUMNS,
        albumSortId = this[GalleryPreferenceKeys.albumSortId]
            ?: GalleryAlbumSortIds.MANUAL,
        dockOrder = this[GalleryPreferenceKeys.dockOrder]
            ?.let(::decodeStringList)
            ?: GalleryPrefs.DEFAULT_DOCK_ORDER,
        manualMoreOrder = this[GalleryPreferenceKeys.manualMoreOrder]
            ?.let(::decodeStringList)
            ?: emptyList(),
        albumShowInPhotos = storedVisibility,
        manuallyAddedOtherAlbumNames = this[GalleryPreferenceKeys.manuallyAddedOtherAlbumNames]
            ?.let(::decodeStringList)
            ?: emptyList(),
        removedOtherAlbumPaths = this[GalleryPreferenceKeys.removedOtherAlbumPaths]
            ?.let(::decodeStringList)
            ?: emptyList(),
        dynamicColors = this[GalleryPreferenceKeys.dynamicColors] ?: false,
        useMetaDate = this[GalleryPreferenceKeys.useMetaDate] ?: true,
        showHiddenFolders = this[GalleryPreferenceKeys.showHiddenFolders] ?: false,
    ).normalized()
}

private fun MutablePreferences.write(prefs: GalleryPrefs) {
    this[GalleryPreferenceKeys.theme] = prefs.theme.name.lowercase()
    this[GalleryPreferenceKeys.columns] = prefs.columns
    this[GalleryPreferenceKeys.albumSortId] = prefs.albumSortId
    this[GalleryPreferenceKeys.dockOrder] = encodeStringList(prefs.dockOrder)
    this[GalleryPreferenceKeys.manualMoreOrder] = encodeStringList(prefs.manualMoreOrder)
    this[GalleryPreferenceKeys.albumShowInPhotos] = encodeBooleanMap(prefs.albumShowInPhotos)
    this[GalleryPreferenceKeys.manuallyAddedOtherAlbumNames] =
        encodeStringList(prefs.manuallyAddedOtherAlbumNames)
    this[GalleryPreferenceKeys.removedOtherAlbumPaths] = encodeStringList(prefs.removedOtherAlbumPaths)
    this[GalleryPreferenceKeys.dynamicColors] = prefs.dynamicColors
    this[GalleryPreferenceKeys.useMetaDate] = prefs.useMetaDate
    this[GalleryPreferenceKeys.showHiddenFolders] = prefs.showHiddenFolders
}

private fun encodeStringList(values: List<String>): String =
    JSONArray().apply { values.forEach { put(it) } }.toString()

private fun decodeStringList(value: String): List<String> = try {
    val array = JSONArray(value)
    List(array.length()) { index -> array.getString(index) }
} catch (_: JSONException) {
    emptyList()
} catch (_: ClassCastException) {
    emptyList()
}

private fun encodeBooleanMap(values: Map<String, Boolean>): String =
    JSONObject().apply { values.forEach { (key, value) -> put(key, value) } }.toString()

private fun decodeBooleanMap(value: String): Map<String, Boolean> = try {
    val json = JSONObject(value)
    buildMap {
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (json.opt(key) is Boolean) put(key, json.getBoolean(key))
        }
    }
} catch (_: JSONException) {
    emptyMap()
}
