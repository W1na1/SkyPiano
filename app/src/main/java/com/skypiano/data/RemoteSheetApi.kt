package com.skypiano.data

import android.content.Context
import android.net.Uri
import com.skypiano.model.RemoteIndex
import com.skypiano.model.RemoteSheet
import com.skypiano.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 在线共享曲库：StageGuard/SkyAutoPlayerScript 的 shared_sheets。
 * 索引 = 仓库根目录 shared_sheets.json；单曲 = shared_sheets/ 目录下的 txt（SkyStudio JSON 格式）。
 * 多个镜像按顺序尝试，索引全部失败时回退到本地缓存。
 */
class RemoteSheetApi(context: Context) {

    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "cache/shared_index.json").apply { parentFile?.mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class IndexResult(val sheets: List<RemoteSheet>, val fromCache: Boolean)

    suspend fun fetchIndex(): IndexResult = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (base in BASES) {
            try {
                val bytes = get(base + INDEX_PATH)
                val index = json.decodeFromString<RemoteIndex>(SkyStudioParser.decode(bytes))
                val sheets = index.sheets.filter { it.file.isNotBlank() }
                if (sheets.isEmpty()) throw IllegalStateException("索引为空")
                runCatching { cacheFile.writeBytes(bytes) }
                return@withContext IndexResult(sheets, fromCache = false)
            } catch (e: Exception) {
                lastError = e
            }
        }
        // 所有镜像都失败：尝试上次缓存的索引
        if (cacheFile.exists()) {
            runCatching {
                val index = json.decodeFromString<RemoteIndex>(SkyStudioParser.decodeFile(cacheFile))
                val sheets = index.sheets.filter { it.file.isNotBlank() }
                if (sheets.isNotEmpty()) return@withContext IndexResult(sheets, fromCache = true)
            }
        }
        throw IllegalStateException(
            "获取在线曲库失败（已尝试 ${BASES.size} 个镜像）：${lastError?.message ?: "网络不可用"}",
            lastError
        )
    }

    suspend fun fetchSheetText(sheet: RemoteSheet): String = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (base in BASES) {
            try {
                val bytes = get(base + SHEET_DIR + Uri.encode(sheet.file))
                return@withContext SkyStudioParser.decode(bytes)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw IllegalStateException("下载曲谱『${sheet.name}』失败：${lastError?.message ?: "网络不可用"}", lastError)
    }

    /** 下载单个曲谱并转成 [Song]，id 使用 [onlineId] 以便复用用户谱的保存/覆盖/删除逻辑 */
    suspend fun fetchSong(sheet: RemoteSheet, id: String = onlineId(sheet.file)): Song {
        val text = fetchSheetText(sheet)
        return SkyStudioParser.parse(
            text = text,
            id = id,
            fallbackTitle = sheet.name.ifBlank { "未命名乐谱" },
            extraTags = listOf(TAG_ONLINE),
            fallbackAuthor = sheet.author
        )
    }

    private fun get(url: String): ByteArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 20_000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SkyPiano/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val TAG_ONLINE = "在线"
        const val ID_PREFIX = "user_online_"
        private const val INDEX_PATH = "shared_sheets.json"
        private const val SHEET_DIR = "shared_sheets/"

        /** 镜像顺序：本机实测 fastly.jsdelivr.net 可用且快，其余作为兜底 */
        private val BASES = listOf(
            "https://fastly.jsdelivr.net/gh/StageGuard/SkyAutoPlayerScript@master/",
            "https://cdn.jsdelivr.net/gh/StageGuard/SkyAutoPlayerScript@master/",
            "https://dl.skyautoplayerscript.stageguard.top/",
            "https://raw.githubusercontent.com/StageGuard/SkyAutoPlayerScript/master/"
        )

        private val MD5_CHARS = "0123456789abcdef".toCharArray()

        fun onlineId(file: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(file.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(ID_PREFIX)
            for (b in digest) {
                sb.append(MD5_CHARS[(b.toInt() shr 4) and 0x0F])
                sb.append(MD5_CHARS[b.toInt() and 0x0F])
            }
            return sb.toString()
        }
    }
}
