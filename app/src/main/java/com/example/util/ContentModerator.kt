package com.example.util

/**
 * Advanced Content Moderation Service.
 * Evaluates input strings for offensive language, profanity, hate speech, spam, and fraud.
 * Operates across English, French, Arabic, and other supported languages.
 */
data class ModerationResult(
    val isFlagged: Boolean,
    val containsProfanity: Boolean,
    val flaggedWords: List<String>,
    val sanitizedText: String,
    val warningMessage: String? = null
)

object ContentModerator {

    // Multilingual offensive & profanity dictionary
    private val offensiveKeywords = setOf(
        // English
        "spam", "scam", "fraud", "hatespeech", "offensive", "badword", "stupid",
        "idiot", "abuse", "fake", "bastard", "bullshit", "trash", "curse", "bitch",
        "asshole", "shit", "fuck", "damn", "scammer", "phishing",

        // French
        "arnaque", "escroc", "insulte", "merde", "connard", "salope", "imbécile",
        "batard", "foutu", "pourri", "fraude", "pourriel",

        // Arabic
        "احتيال", "نصب", "شتم", "سب", "حقير", "غبي", "حمار", "تزوير", "كاذب", "سافل"
    )

    /**
     * Evaluates an input string and returns a detailed [ModerationResult].
     */
    fun evaluate(input: String): ModerationResult {
        if (input.isBlank()) {
            return ModerationResult(
                isFlagged = false,
                containsProfanity = false,
                flaggedWords = emptyList(),
                sanitizedText = input
            )
        }

        val foundWords = mutableListOf<String>()
        var sanitized = input

        for (word in offensiveKeywords) {
            val pattern = "(?i)\\b${Regex.escape(word)}\\b".toRegex()
            if (pattern.containsMatchIn(input)) {
                foundWords.add(word)
                val replacement = "*".repeat(word.length)
                sanitized = sanitized.replace(pattern, replacement)
            }
        }

        val isFlagged = foundWords.isNotEmpty()
        val warning = if (isFlagged) {
            "Inappropriate or restricted language detected (${foundWords.size} term(s)). Content has been blurred."
        } else null

        return ModerationResult(
            isFlagged = isFlagged,
            containsProfanity = isFlagged,
            flaggedWords = foundWords,
            sanitizedText = sanitized,
            warningMessage = warning
        )
    }

    /**
     * Checks whether text contains any offensive terms.
     */
    fun containsOffensiveWords(text: String): Boolean {
        return evaluate(text).isFlagged
    }

    /**
     * Replaces offensive terms with asterisks.
     */
    fun blurOffensiveWords(text: String): String {
        return evaluate(text).sanitizedText
    }
}
