package com.skypiano.data

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 键位坐标：由 1 号键中心 (x1,y1) 和 15 号键中心 (x2,y2) 线性插值出 3 行 × 5 列共 15 个键。
 * 不假设 1 号键在哪个角，任何对角组合都能正确插值。
 */
data class PianoCoords(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    fun keyCenter(key: Int): Offset {
        val idx = (key - 1).coerceIn(0, 14)
        val col = idx % 5
        val row = idx / 5
        val x = x1 + (x2 - x1) * col / 4f
        val y = y1 + (y2 - y1) * row / 2f
        return Offset(x, y)
    }
}

private val Context.pianoDataStore: DataStore<Preferences> by preferencesDataStore(name = "piano_coords")

class CoordsStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val X1 = floatPreferencesKey("x1")
        val Y1 = floatPreferencesKey("y1")
        val X2 = floatPreferencesKey("x2")
        val Y2 = floatPreferencesKey("y2")
        val SAVED = booleanPreferencesKey("saved")
    }

    val coords: Flow<PianoCoords?> = appContext.pianoDataStore.data.map { p ->
        val x1 = p[Keys.X1] ?: return@map null
        val y1 = p[Keys.Y1] ?: return@map null
        val x2 = p[Keys.X2] ?: return@map null
        val y2 = p[Keys.Y2] ?: return@map null
        if (p[Keys.SAVED] == true) PianoCoords(x1, y1, x2, y2) else null
    }

    suspend fun save(coords: PianoCoords) {
        appContext.pianoDataStore.edit { p ->
            p[Keys.X1] = coords.x1
            p[Keys.Y1] = coords.y1
            p[Keys.X2] = coords.x2
            p[Keys.Y2] = coords.y2
            p[Keys.SAVED] = true
        }
    }

    suspend fun clear() {
        appContext.pianoDataStore.edit { it.clear() }
    }
}
