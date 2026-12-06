package com.nuvio.tv.core.util

import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination
import java.util.Locale

/**
 * Pinyin helpers for the TVBox-style search page. Converts a title to pinyin (or its
 * first letters) and matches it against a typed prefix, so typing "l" or "liu" finds
 * Chinese titles such as "流浪地球".
 */
object PinyinUtils {

    private val outputFormat = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    /** Pinyin of a single character, or null when the character has no pinyin. */
    private fun charPinyin(char: Char): String? = try {
        PinyinHelper.toHanyuPinyinStringArray(char, outputFormat)?.firstOrNull()
    } catch (_: BadHanyuPinyinOutputFormatCombination) {
        null
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /** Full pinyin of each character, non-letters/digits stripped, lowercase. */
    fun toPinyin(title: String): String = normalize(buildString {
        title.forEach { char ->
            append(charPinyin(char) ?: char.toString())
        }
    })

    /** First letter of each character's pinyin ("流浪地球" -> "lldq"). */
    fun toPinyinFirstLetters(title: String): String = normalize(buildString {
        title.forEach { char ->
            append(charPinyin(char)?.firstOrNull() ?: char)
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
