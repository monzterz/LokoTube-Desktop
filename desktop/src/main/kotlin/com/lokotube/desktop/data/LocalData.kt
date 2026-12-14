/**
 * LOKOTUBE (C) 2026, derived from Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.lokotube.desktop.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.lokotube.desktop.AppFiles
import com.lokotube.desktop.playback.SongCache
import com.lokotube.desktop.playback.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Properties

/** A setting that survives restarts. */
class Pref<T>(private val key: String, default: T, private val parse: (String) -> T) {
    private val state = mutableStateOf(Settings.stored(key)?.let(parse) ?: default)

    var value: T
        get() = state.value
        set(new) {
            state.value = new
            Settings.store(key, new.toString())
        }
}

object Settings {
    private val file = File(AppFiles.root, "settings.properties")
    private val values = Properties().apply { if (file.exists()) file.inputStream().use(::load) }

    fun stored(key: String): String? = values.getProperty(key)

    @Synchronized
    fun store(key: String, value: String) {
        values.setProperty(key, value)
        file.outputStream().use { values.store(it, null) }
    }

    val translator = Pref("translator", false, String::toBoolean)
    val translateLanguage = Pref("translate_language", "en") { it }
    val normalize = Pref("normalize", true, String::toBoolean)
    val highQuality = Pref("high_quality", true, String::toBoolean)
    val closeToTray = Pref("close_to_tray", false, String::toBoolean)
    val volume = Pref("volume", 1f, String::toFloat)
    val crossfadeSeconds = Pref("crossfade_seconds", 0, String::toInt)
    val autoplay = Pref("autoplay", true, String::toBoolean)
    val hideExplicit = Pref("hide_explicit", false, String::toBoolean)
    val hideVideos = Pref("hide_videos", false, String::toBoolean)
    val theme = Pref("theme", "dark") { it }
    val openNowPlaying = Pref("open_now_playing", true, String::toBoolean)
    val mono = Pref("mono", false, String::toBoolean)
    val sponsorBlock = Pref("sponsor_block", true, String::toBoolean)

    /** Megabytes of songs kept to play again at once (and offline); downloads don't count. */
    val songCacheMb = Pref("song_cache_mb", 1024, String::toInt)
    val eqEnabled = Pref("eq_enabled", false, String::toBoolean)
    val eqGains = Pref("eq_gains", "0,0,0,0,0,0,0,0,0,0") { it }

    /** Loudness, in dB, applied before the bands; the automatic headroom still keeps it from clipping. */
    val eqPreamp = Pref("eq_preamp", 0, String::toInt)
}

private val json = Json { ignoreUnknownKeys = true }

private fun <T> readList(file: File, read: (String) -> List<T>): List<T> =
    runCatching { read(file.readText()) }.getOrDefault(emptyList())

@Serializable
data class BlockedChannel(val id: String, val name: String)

/** Artists/channels the user hid from Home, search and recommendations. */
object BlockedChannels {
    private val serializer = ListSerializer(BlockedChannel.serializer())
    private val file = File(AppFiles.root, "blocked_channels.json")
    val channels = mutableStateListOf<BlockedChannel>().apply { addAll(readList(file) { json.decodeFromString(serializer, it) }) }

    private fun save() = file.writeText(json.encodeToString(serializer, channels.toList()))

    fun contains(id: String): Boolean = channels.any { it.id == id }

    fun block(id: String, name: String) {
        if (channels.none { it.id == id }) {
            channels.add(BlockedChannel(id, name))
            save()
        }
    }

    fun unblock(id: String) {
        if (channels.removeAll { it.id == id }) save()
    }
}

/** What was played on this computer, newest first. */
object History {
    private const val LIMIT = 300
    private val serializer = ListSerializer(Track.serializer())
    private val file = File(AppFiles.root, "history.json")
    val tracks = mutableStateListOf<Track>().apply { addAll(readList(file) { json.decodeFromString(serializer, it) }) }

    fun add(track: Track) {
        tracks.removeAll { it.id == track.id }
        tracks.add(0, track)
        while (tracks.size > LIMIT) tracks.removeLast()
        file.writeText(json.encodeToString(serializer, tracks.toList()))
    }
}

/** Songs the user pinned to the top of Home. */
object SpeedDial {
    private const val LIMIT = 8
    private val serializer = ListSerializer(Track.serializer())
    private val file = File(AppFiles.root, "speed_dial.json")
    val tracks = mutableStateListOf<Track>().apply { addAll(readList(file) { json.decodeFromString(serializer, it) }) }

    private fun save() = file.writeText(json.encodeToString(serializer, tracks.toList()))

    fun has(id: String) = tracks.any { it.id == id }

    fun toggle(track: Track) {
        if (!tracks.removeAll { it.id == track.id }) {
            tracks.add(0, track)
            while (tracks.size > LIMIT) tracks.removeLast()
        }
        save()
    }
}

/** The last things searched for. */
object RecentSearches {
    private const val LIMIT = 10
    private val serializer = ListSerializer(String.serializer())
    private val file = File(AppFiles.root, "searches.json")
    val queries = mutableStateListOf<String>().apply { addAll(readList(file) { json.decodeFromString(serializer, it) }) }

    private fun save() = file.writeText(json.encodeToString(serializer, queries.toList()))

    fun add(query: String) {
        queries.removeAll { it.equals(query, ignoreCase = true) }
        queries.add(0, query)
        while (queries.size > LIMIT) queries.removeLast()
        save()
    }

    fun remove(query: String) {
        queries.remove(query)
        save()
    }

    fun clear() {
        if (queries.isEmpty()) return
        queries.clear()
        save()
    }
}

/** Songs kept for offline use, outside the cache that trims itself. */
object Downloads {
    private val serializer = ListSerializer(Track.serializer())
    private val dir = File(AppFiles.root, "downloads").apply { mkdirs() }
    private val list = File(AppFiles.root, "downloads.json")
    val tracks = mutableStateListOf<Track>().apply { addAll(readList(list) { json.decodeFromString(serializer, it) }) }

    private fun save() = list.writeText(json.encodeToString(serializer, tracks.toList()))

    fun fileFor(id: String) = File(dir, "$id.audio")

    fun has(id: String) = tracks.any { it.id == id }

    suspend fun add(track: Track) {
        val song = SongCache.get(track.id)
        if (song.file != fileFor(track.id)) song.file.copyTo(fileFor(track.id), overwrite = true)
        if (!has(track.id)) tracks.add(0, track)
        save()
    }

    fun remove(id: String) {
        tracks.removeAll { it.id == id }
        fileFor(id).delete()
        save()
    }
}

/** A video saved to the user's Videos folder as a single playable file. */
@Serializable
data class SavedVideo(
    val id: String,
    val title: String,
    val path: String,
    val bytes: Long,
    val savedAt: Long,
)

/** Downloaded videos, in a folder the user can open outside LokoTube. */
object VideoDownloads {
    private val serializer = ListSerializer(SavedVideo.serializer())

    /** ~/Videos/LokoTube (the same physical folder on every platform). */
    val dir = File(System.getProperty("user.home"), "Videos/LokoTube").apply { mkdirs() }

    private val list = File(AppFiles.root, "video_downloads.json")
    val videos = mutableStateListOf<SavedVideo>().apply { addAll(readList(list) { json.decodeFromString(serializer, it) }) }

    private fun save() = list.writeText(json.encodeToString(serializer, videos.toList()))

    /** The saved file for [id], when it is still on disk. */
    fun find(id: String): SavedVideo? = videos.firstOrNull { it.id == id }?.takeIf { File(it.path).exists() }

    /** A free file name for a new download, based on the title (characters a file system rejects are replaced). */
    fun newFile(title: String, id: String, extension: String): File {
        val base = "$title [$id]".replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(90).ifBlank { id }
        var file = File(dir, "$base.$extension")
        var copy = 2
        while (file.exists()) {
            file = File(dir, "$base ($copy).$extension")
            copy++
        }
        return file
    }

    fun add(video: SavedVideo) {
        videos.removeAll { it.id == video.id }
        videos.add(0, video)
        save()
    }

    fun remove(id: String) {
        videos.firstOrNull { it.id == id }?.let { File(it.path).delete() }
        videos.removeAll { it.id == id }
        save()
    }
}

/** An equalizer curve the user named and kept. */
@Serializable
data class EqProfile(val name: String, val gains: String, val preamp: Int)

/** The equalizer curves the user saved, newest first. The built-in presets live in `playback/Equalizer.kt`. */
object EqProfiles {
    private val serializer = ListSerializer(EqProfile.serializer())
    private val file = File(AppFiles.root, "eq_profiles.json")
    val all = mutableStateListOf<EqProfile>().apply { addAll(readList(file) { json.decodeFromString(serializer, it) }) }

    private fun save() = runCatching { file.writeText(json.encodeToString(serializer, all.toList())) }

    /** Adds [profile], replacing one with the same name. */
    fun put(profile: EqProfile) {
        all.removeAll { it.name.equals(profile.name, ignoreCase = true) }
        all.add(0, profile)
        save()
    }

    fun remove(name: String) {
        if (all.removeAll { it.name.equals(name, ignoreCase = true) }) save()
    }
}

/**
 * A song's lyrics can come a fixed amount early or late (the source timed them off, or the clock
 * the words were written against is not this master). Here each song keeps its own nudge, in
 * milliseconds, positive meaning later — the same idea as the phone's lyric offset.
 */
object LyricsTiming {
    /** What one press of the footer buttons moves the lyrics by. */
    const val STEP_MS = 100L

    /** Past this it is more likely the wrong lyrics for the song than mistimed ones. */
    const val LIMIT_MS = 2_000L

    private val serializer = MapSerializer(String.serializer(), Long.serializer())
    private val file = File(AppFiles.root, "lyrics_timing.json")
    private val offsets =
        mutableStateMapOf<String, Long>().apply {
            runCatching { json.decodeFromString(serializer, file.readText()) }
                .getOrDefault(emptyMap())
                .forEach { (id, ms) -> put(id, ms) }
        }

    /** How far [id]'s lyrics are moved; 0 when they play as the source timed them. */
    fun offset(id: String): Long = offsets[id] ?: 0L

    /** Moves [id]'s lyrics by [deltaMs], and answers the offset they now have. */
    @Synchronized
    fun nudge(id: String, deltaMs: Long): Long = set(id, (offsets[id] ?: 0L) + deltaMs)

    @Synchronized
    fun set(id: String, ms: Long): Long {
        val clamped = ms.coerceIn(-LIMIT_MS, LIMIT_MS)
        if (clamped == 0L) {
            if (offsets.remove(id) != null) save()
        } else {
            offsets[id] = clamped
            save()
        }
        return clamped
    }

    @Synchronized
    fun clear() {
        if (offsets.isEmpty()) return
        offsets.clear()
        save()
    }

    private fun save() = runCatching { file.writeText(json.encodeToString(serializer, offsets.toMap())) }
}

/** Where a video was left off, so opening it again carries on instead of starting over. */
@Serializable
data class VideoProgress(
    val id: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

/** Watch positions for videos; Shorts and clips are too short to be worth resuming. */
object VideoPositions {
    private const val LIMIT = 200
    private const val REWRITE_MS = 3_000L

    /** Shorter than this is a fresh start, not a place to carry on from. */
    const val MIN_RESUME_MS = 5_000L

    /** Shorts and clips are too short to be worth resuming, so they are never remembered. */
    const val MIN_DURATION_MS = 60_000L

    /** Past this share of the video it counts as watched, and the next open starts from the top. */
    private const val FINISHED_SHARE = 0.95

    private val serializer = ListSerializer(VideoProgress.serializer())
    private val file = File(AppFiles.root, "video_positions.json")
    private val entries = readList(file) { json.decodeFromString(serializer, it) }.toMutableList()

    /** True when [positionMs] is a place worth carrying on from in a video of [durationMs]. */
    fun worthRemembering(positionMs: Long, durationMs: Long): Boolean =
        durationMs >= MIN_DURATION_MS && positionMs >= MIN_RESUME_MS && positionMs <= (durationMs * FINISHED_SHARE).toLong()

    /** Where [id] was left off, or 0 to start from the beginning. */
    @Synchronized
    fun pointFor(id: String): Long =
        entries.firstOrNull { it.id == id }?.takeIf { worthRemembering(it.positionMs, it.durationMs) }?.positionMs ?: 0L

    @Synchronized
    fun record(id: String, positionMs: Long, durationMs: Long) {
        val previous = entries.firstOrNull { it.id == id }
        if (!worthRemembering(positionMs, durationMs)) {
            // Finished (or barely started): forget it, so the next open starts from the top.
            if (previous != null && entries.removeAll { it.id == id }) save()
            return
        }
        if (previous != null && previous.durationMs == durationMs && kotlin.math.abs(previous.positionMs - positionMs) < REWRITE_MS) return
        entries.removeAll { it.id == id }
        entries.add(0, VideoProgress(id, positionMs, durationMs, System.currentTimeMillis()))
        while (entries.size > LIMIT) entries.removeAt(entries.lastIndex)
        save()
    }

    fun isEmpty(): Boolean = entries.isEmpty()

    @Synchronized
    fun clear() {
        if (entries.isEmpty()) return
        entries.clear()
        save()
    }

    private fun save() = runCatching { file.writeText(json.encodeToString(serializer, entries.toList())) }
}
