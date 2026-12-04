package com.nuvio.tv.core.util

import com.github.promeg.pinyinhelper.Pinyin
import java.util.Locale

/**
 * Pinyin helpers for the TVBox-style search page. Converts a title to pinyin (or its
 * first letters) and matches it against a typed prefix, so typing "l" or "liu" finds
 * Chinese titles such as "流浪地球".
 */
object PinyinUtils {

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /** Full pinyin of each character, non-letters/digits stripped, lowercase. */
    fun toPinyin(title: String): String = normalize(buildString {
        title.forEach { char ->
            append(Pinyin.toPinyin(char))
        }
    })

    /** First letter of each character's pinyin ("流浪地球" -> "lldq"). */
    fun toPinyinFirstLetters(title: String): String = normalize(buildString {
        title.forEach { char ->
            val pinyin = Pinyin.toPinyin(char)
            append(if (pinyin.isEmpty()) char else pinyin.first())
        }
    })

    /**
     * True when [title] matches [query] by any of: direct substring, pinyin first-letter
     * prefix/substring, or full-pinyin prefix/substring. An empty query matches everything.
     */
    fun matchesQuery(title: String, query: String): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return true
        if (normalize(title).contains(q)) return true
        val firstLetters = toPinyinFirstLetters(title)
        if (firstLetters.startsWith(q) || firstLetters.contains(q)) return true
        val fullPinyin = toPinyin(title)
        return fullPinyin.startsWith(q) || fullPinyin.contains(q)
    }
}
