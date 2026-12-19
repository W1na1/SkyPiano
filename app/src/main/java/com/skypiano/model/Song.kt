package com.skypiano.model

import kotlinx.serialization.Serializable

/**
 * 统一乐谱模型：所有来源（内置谱、文本导入）最终都转成这个结构，播放器只认它。
 */
@Serializable
data class Song(
    val id: String = "",
    val title: String,
    val bpm: Int = 100,
    val timeSig: String = "4/4",
    val tags: List<String> = emptyList(),
    val notes: List<Note>
)

/**
 * @param key      琴键编号 1~15（3 行 × 5 列，1 为最低音，15 为最高音）
 * @param beat     起始拍（以四分音符为 1 拍）
 * @param duration 持续拍数
 */
@Serializable
data class Note(
    val key: Int,
    val beat: Double,
    val duration: Double = 1.0
)
