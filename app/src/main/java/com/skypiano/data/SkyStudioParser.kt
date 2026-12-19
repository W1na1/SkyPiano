package com.skypiano.data

import com.skypiano.model.Note
import com.skypiano.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * SkyStudio 曲谱格式解析器，与 StageGuard/SkyAutoPlayerScript 共享曲库保持一致。
 *
 * 文件内容为 JSON 数组：
 *   [{"name":"曲名","author":"作者","bpm":100,
 *     "songNotes":[{"time":0,"key":"1Key0"},{"time":500,"key":"1Key4"}]}]
 *  - time：绝对毫秒时间轴
 *  - key：琴键名 1Key0 ~ 1Key14，对应本应用模型的 key = 编号 + 1（1~15）
 *  - 同一 time 的多个 key 即和弦
 *  - 文件编码可能是 UTF-8 或 UTF-16LE / UTF-16BE（带 BOM）
 *
 * 内置谱、手动导入、在线曲库三处统一用本解析器转成 [Song]。
 */
object SkyStudioParser {

    private const val KEY_COUNT = 15

    /** 内部换算用的固定速度：1 拍 = 500ms，beat = time / 500，完整保留原始毫秒时间轴 */
    private const val OUT_BPM = 120
    private const val MS_PER_BEAT = 60_000.0 / OUT_BPM

    private val KEY_REGEX = Regex("""^(?:\d)?Key(\d{1,2})$""")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 按 BOM 解码：UTF-16LE / UTF-16BE / UTF-8（可带 BOM），无 BOM 默认 UTF-8 */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        return String(bytes, Charsets.UTF_8)
    }

    fun decodeFile(file: java.io.File): String = decode(file.readBytes())

    /**
     * @param id            保存用的 id，留空由调用方决定
     * @param fallbackTitle JSON 内没有 name 字段时使用
     * @param extraTags     附加标签（如来源）
     * @param fallbackAuthor JSON 内没有作者字段时使用
     */
    fun parse(
        text: String,
        id: String = "",
        fallbackTitle: String = "未命名乐谱",
        extraTags: List<String> = emptyList(),
        fallbackAuthor: String = ""
    ): Song {
        val clean = text.trim().removePrefix("\uFEFF").trim()
        if (clean.isEmpty()) throw IllegalArgumentException("曲谱内容为空")

        val root = runCatching { json.parseToJsonElement(clean) }.getOrElse {
            throw IllegalArgumentException("不是有效的 SkyStudio 曲谱（JSON 解析失败）")
        }
        val sheet: JsonObject = when (root) {
            is JsonArray ->
                root.firstOrNull() as? JsonObject
                    ?: throw IllegalArgumentException("JSON 数组里没有曲谱对象")
            is JsonObject -> root
            else -> throw IllegalArgumentException("不是有效的 SkyStudio 曲谱（应为 JSON 数组）")
        }

        val title = sheet.str("name").ifBlank { fallbackTitle }
        val author = sheet.str("author").ifBlank { sheet.str("transcribedBy") }.ifBlank { fallbackAuthor }
        val notesArray = sheet["songNotes"] as? JsonArray
            ?: throw IllegalArgumentException("缺少 songNotes 字段")

        val notes = mutableListOf<Note>()
        for (element in notesArray) {
            val obj = element as? JsonObject ?: continue
            val timeMs = (obj["time"] as? JsonPrimitive)?.doubleOrNull ?: continue
            val keyName = (obj["key"] as? JsonPrimitive)?.contentOrNull ?: continue
            val match = KEY_REGEX.matchEntire(keyName.trim()) ?: continue
            val index = match.groupValues[1].toIntOrNull() ?: continue
            if (index !in 0 until KEY_COUNT) continue
            notes.add(Note(key = index + 1, beat = timeMs / MS_PER_BEAT, duration = 0.6))
        }
        if (notes.isEmpty()) throw IllegalArgumentException("没有解析到任何有效音符")
        notes.sortBy { it.beat }

        val tags = buildList {
            addAll(extraTags)
            if (author.isNotBlank()) add(author)
        }.distinct()

        return Song(id = id, title = title, bpm = OUT_BPM, tags = tags, notes = notes)
    }

    private fun JsonObject.str(name: String): String =
        (this[name] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
}
