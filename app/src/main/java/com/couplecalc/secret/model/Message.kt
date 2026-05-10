package com.couplecalc.secret.model

data class Message(
    val id: String,
    val ts: Long,
    val senderId: String,
    val type: String,
    val text: String?,
    val mediaUrl: String?,
    val durationMs: Long?,
    val edited: Boolean,
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_VOICE = "voice"
        const val TYPE_IMAGE = "image"
        const val TYPE_VIDEO = "video"
    }
}
