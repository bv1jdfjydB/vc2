package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ephemeral_messages",
    indices = [
        Index(value = ["senderId", "receiverId"]),
        Index(value = ["receiverId", "isRead"]),
        Index(value = ["createdAt"]),
        Index(value = ["expiresAt"])
    ]
)
data class EphemeralMessageEntity(
    @PrimaryKey val id: String,
    val senderId: String,
    val senderName: String,
    val receiverId: String,
    val content: String,
    val mediaType: String, // "TEXT", "IMAGE", "VIDEO", "VOICE", "BURN_ON_READ"
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + (24 * 3600 * 1000L), // 24-Hour TTL timestamp
    val isRead: Boolean = false,
    val isSelfDestructed: Boolean = false,
    val isBurnOnRead: Boolean = false, // When true, message self-destructs after being read
    val readAt: Long? = null,
    val burnCountdownSeconds: Int = 5, // Timer countdown before purging upon read
    val isEncrypted: Boolean = true,
    val encryptionAlgorithm: String = "AES-GCM-256",
    val cachedAt: Long = System.currentTimeMillis(),
    val isSaved: Boolean = false,
    val reactionsJson: String = "{}",
    val audioUrl: String = "",
    val durationMs: Long = 0L,
    val waveform: String = "[]"
) {
    fun parsedReactions(): Map<String, String> = parseReactionsJson(reactionsJson)

    fun parsedWaveform(): List<Int> = parseWaveformJson(waveform)

    companion object {
        fun parseWaveformJson(json: String?): List<Int> {
            if (json.isNullOrBlank() || json == "[]") return emptyList()
            return try {
                val arr = org.json.JSONArray(json)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        add(arr.optInt(i, 25).coerceIn(5, 100))
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun serializeWaveformJson(samples: List<Int>): String {
            if (samples.isEmpty()) return "[]"
            val arr = org.json.JSONArray()
            samples.take(120).forEach { arr.put(it.coerceIn(5, 100)) }
            return arr.toString()
        }

        fun parseReactionsJson(json: String?): Map<String, String> {
            if (json.isNullOrBlank() || json == "{}") return emptyMap()
            return try {
                val obj = org.json.JSONObject(json)
                buildMap {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = obj.optString(k, "")
                        if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                    }
                }
            } catch (_: Exception) {
                emptyMap()
            }
        }

        fun serializeReactionsJson(reactions: Map<String, String>): String {
            if (reactions.isEmpty()) return "{}"
            val obj = org.json.JSONObject()
            reactions.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    obj.put(k, v.take(16))
                }
            }
            return obj.toString()
        }
    }
}
