package com.skypiano.model

import kotlinx.serialization.Serializable

/**
 * 在线共享曲库（StageGuard/SkyAutoPlayerScript）的索引条目。
 * 索引文件 shared_sheets.json 里还有 keyCount、pitchLevel 等字段，这里只取用到的部分。
 */
@Serializable
data class RemoteSheet(
    val name: String = "",
    val file: String = "",
    val author: String = "",
    val desc: String = "",
    val bpm: Int = 0,
    val noteCount: Int = 0
)

@Serializable
data class RemoteIndex(
    val sheets: List<RemoteSheet> = emptyList()
)
