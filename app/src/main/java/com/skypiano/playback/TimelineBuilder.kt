package com.skypiano.playback

import com.skypiano.model.Song

/** 一个时间点要同时按下的所有琴键 */
data class TimedEvent(val timeMs: Long, val keys: List<Int>)

object TimelineBuilder {

    /** 起始时间相差不超过该值的音符视为和弦（同一拍） */
    private const val CHORD_WINDOW_MS = 15L

    fun build(song: Song): List<TimedEvent> {
        if (song.bpm <= 0) return emptyList()
        val beatMs = 60_000.0 / song.bpm
        val sorted = song.notes.filter { it.key in 1..15 }.sortedBy { it.beat }
        val events = mutableListOf<TimedEvent>()
        for (note in sorted) {
            val timeMs = (note.beat * beatMs).toLong().coerceAtLeast(0L)
            val last = events.lastOrNull()
            if (last != null && timeMs - last.timeMs <= CHORD_WINDOW_MS) {
                if (!last.keys.contains(note.key)) {
                    events[events.size - 1] = last.copy(keys = last.keys + note.key)
                }
            } else {
                events.add(TimedEvent(timeMs, listOf(note.key)))
            }
        }
        return events
    }

    fun totalDurationMs(song: Song): Long {
        if (song.bpm <= 0) return 0L
        val beatMs = 60_000.0 / song.bpm
        val lastBeat = song.notes.maxOfOrNull { it.beat + it.duration } ?: 0.0
        return (lastBeat * beatMs).toLong()
    }
}
