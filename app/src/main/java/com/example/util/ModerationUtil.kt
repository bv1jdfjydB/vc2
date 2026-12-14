package com.example.util

/**
 * Keyword-based moderation utility to automatically detect and blur/censor offensive language in comments and posts.
 */
object ModerationUtil {

    private val offensiveKeywords = listOf(
        "spam", "scam", "fraud", "hatespeech", "offensive",
        "badword", "stupid", "idiot", "abuse", "fake"
    )

    /**
     * Checks if text contains offensive/inappropriate keywords.
     */
    fun containsOffensiveWords(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return offensiveKeywords.any { lower.contains(it) }
    }

    /**
     * Replaces offensive words in text with asterisks.
     */
    fun sanitizeText(text: String): String {
        if (text.isBlank()) return text
        var result = text
        for (word in offensiveKeywords) {
            val regex = "(?i)\\b$word\\b".toRegex()
            val replacement = "*".repeat(word.length)
            result = result.replace(regex, replacement)
        }
        return result
    }
}
