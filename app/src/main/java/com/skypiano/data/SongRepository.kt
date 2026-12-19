package com.skypiano.data

import android.content.Context
import com.skypiano.model.Song
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 谱库仓库：
 *  - 内置谱来自 assets/sheets 目录下的 SkyStudio 格式 txt（与在线共享曲库同一格式）
 *  - 用户导入谱、在线导入谱存为 filesDir/songs 目录下的 json 文件（内部 Song 模型）
 */
class SongRepository(context: Context) {

    private val appContext = context.applicationContext
    private val userDir = File(appContext.filesDir, "songs").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private var builtInCache: List<Song>? = null

    fun builtInSongs(): List<Song> {
        builtInCache?.let { return it }
        val names = appContext.assets.list("sheets")
            ?.filter { it.endsWith(".txt") }
            ?.sorted()
            ?: emptyList()
        val list = names.mapNotNull { name ->
            val base = name.removeSuffix(".txt")
            runCatching {
                val bytes = appContext.assets.open("sheets/$name").use { it.readBytes() }
                SkyStudioParser.parse(
                    text = SkyStudioParser.decode(bytes),
                    id = "builtin_$base",
                    fallbackTitle = base
                )
            }.getOrNull()
        }
        builtInCache = list
        return list
    }

    fun userSongs(): List<Song> {
        val files = userDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }.mapNotNull { f ->
            runCatching { json.decodeFromString<Song>(f.readText()) }.getOrNull()
        }
    }

    fun allSongs(): List<Song> = builtInSongs() + userSongs()

    fun saveUserSong(song: Song): Song {
        val id = song.id.ifBlank { "user_${System.currentTimeMillis()}" }
        val saved = song.copy(id = id)
        File(userDir, "$id.json").writeText(json.encodeToString(saved))
        return saved
    }

    fun deleteUserSong(song: Song): Boolean {
        if (!song.id.startsWith("user_")) return false
        return File(userDir, "${song.id}.json").delete()
    }
}
