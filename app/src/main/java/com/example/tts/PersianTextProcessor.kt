package com.example.tts

import com.example.data.PokkaSettings
import com.example.data.local.PronunciationEntryEntity

/**
 * Lightweight user pre-processing applied before passing text to Pokka's
 * built-in Rust PokkaFrontend (which handles official normalization & tokenization).
 */
object PersianTextProcessor {

    private val emojiAndSymbolRegex = Regex(
        "[\\p{So}\\p{Cn}\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u27BF\\uFE0F\\u200D]+",
    )

    private val multiSpaceRegex = Regex("[ \\t]+")
    private val lineBreakNormalizeRegex = Regex("\\r\\n|\\r")
    private val paragraphBreakRegex = Regex("[ \\t]*\\n(?:[ \\t]*\\n)+[ \\t]*")
    private val singleNewlineRegex = Regex("\\n+")

    fun preprocess(
        rawText: String,
        settings: PokkaSettings,
        dictionaryEntries: List<PronunciationEntryEntity>,
    ): String = preprocess(
        rawText = rawText,
        stripEmojis = settings.stripEmojisAndSymbols,
        dictionaryEnabled = settings.dictionaryEnabled,
        dictionaryEntries = dictionaryEntries,
    )

    fun preprocess(
        rawText: String,
        stripEmojis: Boolean,
        dictionaryEnabled: Boolean,
        dictionaryEntries: List<PronunciationEntryEntity>,
    ): String {
        if (rawText.isBlank()) return ""
        var text = rawText

        if (stripEmojis) {
            text = emojiAndSymbolRegex.replace(text, " ")
        }

        if (dictionaryEnabled && dictionaryEntries.isNotEmpty()) {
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

        // Collapse single hard-wrapped newlines into spaces so Pokka doesn't insert
        // a 350 ms paragraph pause mid-sentence; keep blank lines as paragraph breaks.
        val normalizedBreaks = lineBreakNormalizeRegex.replace(text, "\n")
        return paragraphBreakRegex.split(normalizedBreaks)
            .map { para ->
                multiSpaceRegex.replace(singleNewlineRegex.replace(para, " "), " ").trim()
            }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
}
