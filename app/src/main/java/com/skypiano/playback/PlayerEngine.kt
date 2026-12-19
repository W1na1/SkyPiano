package com.skypiano.playback

import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import com.skypiano.data.PianoCoords
import com.skypiano.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 播放引擎：把乐谱换算成绝对时间轴，用 uptimeMillis 基准循环调度，避免 delay 累加漂移。
 * 支持播放列表切换（上一首/下一首）；真正的手势注入交给无障碍服务（通过 [executor] 回调）。
 */
object PlayerEngine {

    enum class State { IDLE, PLAYING, PAUSED }

    fun interface Executor {
        fun tap(points: List<Offset>, durationMs: Long): Boolean
    }

    private const val TAP_MS = 60L
    private const val TEST_GAP_MS = 450L
    private const val KEY_COUNT = 15

    @Volatile
    var executor: Executor? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private var playlist: List<Song> = emptyList()

    @Volatile
    private var currentIndex: Int = -1

    private var events: List<TimedEvent> = emptyList()
    private var coords: PianoCoords? = null
    private var totalMs: Long = 1L
    private var baseUptime: Long = 0L
    private var offsetMs: Long = 0L
    private var nextIndex: Int = 0

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    /** 当前曲目在播放列表中的下标，空列表时为 -1 */
    val trackIndex: Int get() = currentIndex
    val trackCount: Int get() = playlist.size

    /** 设置播放列表并定位到 startIndex（不自动开始播放） */
    @Synchronized
    fun setPlaylist(songs: List<Song>, startIndex: Int, pianoCoords: PianoCoords?) {
        job?.cancel()
        job = null
        playlist = songs
        currentIndex = if (songs.isEmpty()) -1 else startIndex.coerceIn(0, songs.size - 1)
        if (pianoCoords != null) coords = pianoCoords
        loadCurrent()
        _state.value = State.IDLE
    }

    @Synchronized
    fun updateCoords(pianoCoords: PianoCoords) {
        coords = pianoCoords
    }

    @Synchronized
    fun start() {
        if (events.isEmpty() || coords == null || executor == null) return
        if (_state.value == State.PLAYING) return
        if (_state.value == State.IDLE) {
            offsetMs = 0L
            nextIndex = 0
            _progress.value = 0f
        }
        _state.value = State.PLAYING
        baseUptime = SystemClock.uptimeMillis()
        job?.cancel()
        job = scope.launch { runTimeline() }
    }

    @Synchronized
    fun pause() {
        if (_state.value != State.PLAYING) return
        offsetMs = elapsedNow()
        job?.cancel()
        job = null
        _state.value = State.PAUSED
    }

    @Synchronized
    fun togglePlayPause() {
        when (_state.value) {
            State.PLAYING -> pause()
            else -> start()
        }
    }

    /** 下一首；正在播放时切换后自动继续播放 */
    @Synchronized
    fun next() = switchTrack(+1)

    /** 上一首；正在播放时切换后自动继续播放 */
    @Synchronized
    fun prev() = switchTrack(-1)

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        offsetMs = 0L
        nextIndex = 0
        _progress.value = 0f
        _state.value = State.IDLE
    }

    @Synchronized
    fun clear() {
        job?.cancel()
        job = null
        playlist = emptyList()
        currentIndex = -1
        events = emptyList()
        coords = null
        offsetMs = 0L
        nextIndex = 0
        _title.value = ""
        _progress.value = 0f
        _state.value = State.IDLE
    }

    /** 依次试弹 1~15 号键，用于校准后核对键位 */
    fun testLayout(pianoCoords: PianoCoords) {
        val exec = executor ?: return
        if (_state.value == State.PLAYING) return
        job?.cancel()
        job = scope.launch {
            for (key in 1..KEY_COUNT) {
                if (!isActive) return@launch
                exec.tap(listOf(pianoCoords.keyCenter(key)), TAP_MS)
                delay(TEST_GAP_MS)
            }
        }
    }

    private fun switchTrack(delta: Int) {
        if (playlist.isEmpty()) return
        val wasPlaying = _state.value == State.PLAYING
        job?.cancel()
        job = null
        currentIndex = (currentIndex + delta + playlist.size) % playlist.size
        loadCurrent()
        _state.value = State.IDLE
        if (wasPlaying) start()
    }

    private fun loadCurrent() {
        offsetMs = 0L
        nextIndex = 0
        _progress.value = 0f
        val song = playlist.getOrNull(currentIndex)
        if (song == null) {
            events = emptyList()
            totalMs = 1L
            _title.value = ""
            return
        }
        events = TimelineBuilder.build(song)
        totalMs = TimelineBuilder.totalDurationMs(song).coerceAtLeast(1L)
        _title.value = song.title
    }

    private fun elapsedNow(): Long = offsetMs + (SystemClock.uptimeMillis() - baseUptime)

    private suspend fun CoroutineScope.runTimeline() {
        val c = coords ?: return
        val exec = executor
        while (isActive) {
            if (nextIndex >= events.size) {
                finish()
                return
            }
            val event = events[nextIndex]
            while (isActive) {
                val remain = event.timeMs - elapsedNow()
                if (remain <= 0) break
                if (remain > 4) delay(remain - 2) else Thread.sleep(1)
            }
            if (!isActive) return
            exec?.tap(event.keys.map { c.keyCenter(it) }, TAP_MS)
            nextIndex++
            _progress.value = (elapsedNow().toFloat() / totalMs).coerceIn(0f, 1f)
        }
    }

    private fun finish() {
        offsetMs = 0L
        nextIndex = 0
        _progress.value = 1f
        _state.value = State.IDLE
        job = null
    }
}
