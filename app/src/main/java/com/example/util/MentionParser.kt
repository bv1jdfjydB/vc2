package com.example.util

import com.example.data.local.entities.UserProfileEntity

object MentionParser {
    private val MENTION_REGEX = Regex("""(?:^|\s)@([\p{L}\p{N}_.\-]{2,60})""")

    fun extractMentionTokens(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return MENTION_REGEX.findAll(text)
            .map { it.groupValues[1].trim().trimEnd('.', ',', '!', '?', ':', '؛', '،') }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .toList()
    }

    fun extractMentionedUsers(
        text: String,
        users: List<UserProfileEntity>,
        excludeUserIds: Set<String> = emptySet()
    ): List<UserProfileEntity> {
        val tokens = extractMentionTokens(text)
        if (tokens.isEmpty() || users.isEmpty()) return emptyList()
        val matched = linkedMapOf<String, UserProfileEntity>()
        for (token in tokens) {
            val normalizedToken = token.lowercase()
            val candidate = users.firstOrNull { user ->
                user.id.isNotBlank() &&
                    !excludeUserIds.contains(user.id) &&
                    matchesToken(user, normalizedToken)
            }
            if (candidate != null) {
                matched[candidate.id] = candidate
            }
        }
        return matched.values.toList()
    }

    private fun matchesToken(user: UserProfileEntity, normalizedToken: String): Boolean {
        val cleanHandle = user.handle.trim().trimStart('@').lowercase()
        if (cleanHandle.isNotBlank() && cleanHandle == normalizedToken) return true
        val underscoreName = user.name.trim().replace(Regex("""\s+"""), "_").lowercase()
        if (underscoreName.isNotBlank() && underscoreName == normalizedToken) return true
        val compactName = user.name.trim().replace(Regex("""\s+"""), "").lowercase()
        if (compactName.isNotBlank() && compactName == normalizedToken) return true
        return false
    }

    fun mentionTagForUser(user: UserProfileEntity): String {
        val cleanHandle = user.handle.trim().trimStart('@')
        if (cleanHandle.isNotBlank()) return "@$cleanHandle"
        val cleanName = user.name.trim().replace(Regex("""\s+"""), "_")
        return "@${cleanName.ifBlank { user.id.take(8) }}"
    }

    /**
     * If the user is actively typing an `@query` token at the end of [text], returns the query (which may be empty right after `@`).
     * Returns null when the cursor/end is not inside a `@mention` token.
     */
    fun activeMentionQuery(text: String): String? {
        if (text.isEmpty()) return null
        val match = Regex("""(?:^|\s)@([\p{L}\p{N}_.\-]{0,40})$""").find(text) ?: return null
        return match.groupValues[1]
    }

    fun applyMentionSelection(currentText: String, user: UserProfileEntity): String {
        val tag = mentionTagForUser(user)
        val activeRegex = Regex("""(^|\s)@([\p{L}\p{N}_.\-]{0,40})$""")
        val match = activeRegex.find(currentText)
        return if (match != null) {
            val prefix = currentText.substring(0, match.range.first) + match.groupValues[1]
            "$prefix$tag "
        } else {
            val separator = if (currentText.isBlank() || currentText.endsWith(" ") || currentText.endsWith("\n")) "" else " "
            "$currentText$separator$tag "
        }
    }
}
