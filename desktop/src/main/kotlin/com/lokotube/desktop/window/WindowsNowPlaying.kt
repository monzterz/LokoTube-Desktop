/**
 * LOKOTUBE (C) 2026, derived from Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.lokotube.desktop.window

import io.github.selemba1000.JMTC
import io.github.selemba1000.JMTCButtonCallback
import io.github.selemba1000.JMTCCallbacks
import io.github.selemba1000.JMTCEnabledButtons
import io.github.selemba1000.JMTCMediaType
import io.github.selemba1000.JMTCMusicProperties
import io.github.selemba1000.JMTCPlayingState
import io.github.selemba1000.JMTCSeekCallback
import io.github.selemba1000.JMTCSettings
import io.github.selemba1000.JMTCTimelineProperties
import java.util.concurrent.Executors

/**
 * Windows' media controls: what plays shows in the media flyout, on the lock screen and in the
 * Now Playing widget, and their buttons come back to the player. Windows reads it through System
 * Media Transport Controls; JMTC wraps that, with its native half inside its own jar, so nothing
 * here needs a window handle or a message loop of its own.
 *
 * Everything runs on a thread of its own: the WinRT objects behind the controls belong to the
 * thread that made them, and updates then line up behind one another instead of racing.
 */
internal object WindowsNowPlaying {
    /** Windows is given the song as a timeline from zero to its length. */
    private const val TIMELINE_START_MS = 0L

    /** Not a numbered track: passing it leaves those fields untouched. */
    private const val NO_NUMBER = -1

    private val updates = Executors.newSingleThreadExecutor { Thread(it, "lokotube-now-playing").apply { isDaemon = true } }

    /** What the controls are showing, so the same song is not written again and again. */
    private data class Shown(val id: String, val playing: Boolean, val durationMs: Long)

    @Volatile private var control: JMTC? = null
    @Volatile private var shown: Shown? = null
    @Volatile private var failed = false

    /** Brings the controls up, and has their buttons play, pause, skip and seek. */
    fun listen(play: () -> Unit, pause: () -> Unit, next: () -> Unit, previous: () -> Unit, seek: (Long) -> Unit) {
        if (failed) return
        updates.execute {
            runCatching {
                val controls = JMTC.getInstance(JMTCSettings("LokoTube", "lokotube-desktop"))
                controls.setCallbacks(
                    JMTCCallbacks().apply {
                        onPlay = JMTCButtonCallback { play() }
                        onPause = JMTCButtonCallback { pause() }
                        onStop = JMTCButtonCallback { pause() }
                        onNext = JMTCButtonCallback { next() }
                        onPrevious = JMTCButtonCallback { previous() }
                        onSeek = JMTCSeekCallback { milliseconds -> milliseconds?.let(seek) }
                    },
                )
                // No stop button: pausing is what people press, and Windows shows it beside play.
                controls.setEnabledButtons(JMTCEnabledButtons(true, true, false, true, true))
                controls.setMediaType(JMTCMediaType.Music)
                controls.setPlayingState(JMTCPlayingState.STOPPED)
                controls.setEnabled(true)
                control = controls
            }.onFailure { reason ->
                failed = true
                System.err.println("LokoTube: Windows' media controls are not available ($reason)")
            }
        }
    }

    /** The song now, or nothing when [id] is null. */
    fun show(id: String?, title: String?, artist: String?, album: String?, durationMs: Long, positionMs: Long, playing: Boolean) {
        if (failed) return
        if (id == null) {
            if (shown == null) return
            shown = null
            updates.execute {
                runCatching {
                    control?.setPlayingState(JMTCPlayingState.STOPPED)
                    control?.resetDisplay()
                }
            }
            return
        }
        val now = Shown(id, playing, durationMs)
        if (shown == now) return
        shown = now
        updates.execute {
            val controls = control ?: return@execute
            runCatching {
                controls.setMediaType(JMTCMediaType.Music)
                controls.setMediaProperties(
                    JMTCMusicProperties(
                        title.orEmpty(),
                        artist.orEmpty(),
                        album.orEmpty(),
                        artist.orEmpty(),
                        emptyArray(),
                        NO_NUMBER,
                        NO_NUMBER,
                        // No artwork: JMTC waits on Windows to read it back, and a path it cannot
                        // read would leave that wait spinning.
                        null,
                    ),
                )
                controls.updateDisplay()
                controls.setTimelineProperties(JMTCTimelineProperties(TIMELINE_START_MS, durationMs, TIMELINE_START_MS, durationMs))
                controls.setPosition(positionMs)
                controls.setPlayingState(if (playing) JMTCPlayingState.PLAYING else JMTCPlayingState.PAUSED)
            }.onFailure(::report)
        }
    }

    /** Where the song is after a jump; Windows carries the progress on by itself between jumps. */
    fun position(positionMs: Long) {
        if (failed || shown == null) return
        updates.execute { runCatching { control?.setPosition(positionMs) }.onFailure(::report) }
    }

    private fun report(reason: Throwable) = System.err.println("LokoTube: Windows' media controls were not updated ($reason)")
}