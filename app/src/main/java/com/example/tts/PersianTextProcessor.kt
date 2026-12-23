package com.example.tts

import com.example.data.PokkaSettings
import com.example.data.local.PronunciationEntryEntity

/**
 * Lightweight user pre-processing applied before passing text to Pokka's
 * built-in Rust PokkaFrontend (which handles official normalization & tokenization).
 */
object PersianTextProcessor {

    private val arabicToPersianChars = mapOf(
        '\u064A' to '\u06CC', // ي -> ی
        '\u0649' to '\u06CC', // ى -> ی
        '\u0643' to '\u06A9', // ك -> ک
        '\u06C0' to '\u0647', // ۀ -> ه
        '\u0629' to '\u0647', // ة -> ه
    )

    private val emojiAndSymbolRegex = Regex(
        "[\\p{So}\\p{Cn}\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u27BF\\uFE0F\\u200D]+",
    )

    private val multiSpaceRegex = Regex("[ \\t]+")

    fun preprocess(
        rawText: String,
        settings: PokkaSettings,
        dictionaryEntries: List<PronunciationEntryEntity>,
    ): String {
        if (rawText.isBlank()) return ""
        var text = rawText

        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(arabicToPersianChars[ch] ?: ch)
        }
        text = sb.toString()

        if (settings.stripEmojisAndSymbols) {
            text = emojiAndSymbolRegex.replace(text, " ")
        }

        if (settings.normalizePersianDigits) {
            text = normalizeDigits(text)
        }

        if (settings.dictionaryEnabled && dictionaryEntries.isNotEmpty()) {
            val active = dictionaryEntries
                .filter { it.enabled && it.source.isNotBlank() && it.replacement.isNotBlank() }
                .sortedByDescending { it.source.length }
            for (entry in active) {
                val escaped = Regex.escape(entry.source.trim())
                val isAsciiWord = entry.source.all { it.code < 128 && (it.isLetterOrDigit() || it == '-') }
                val pattern = if (isAsciiWord) {
                    Regex("(?<![A-Za-z0-9])$escaped(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
                } else {
                    Regex(escaped)
                }
                text = pattern.replace(text, Regex.escapeReplacement(entry.replacement.trim()))
            }
        }

        return multiSpaceRegex.replace(text, " ").trim()
    }

    private fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u06F0'..'\u06F9' -> sb.append((ch - '\u06F0' + '0'.code).toChar())
                in '\u0660'..'\u0669' -> sb.append((ch - '\u0660' + '0'.code).toChar())
                '\u066B', '٫' -> sb.append('.')
                '\u066C', '٬' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
