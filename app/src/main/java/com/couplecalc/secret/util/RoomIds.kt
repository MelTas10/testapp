package com.couplecalc.secret.util

import java.security.MessageDigest

object RoomIds {
    fun roomIdFromKey(raw: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val h = md.digest(raw.trim().toByteArray(Charsets.UTF_8))
        return h.joinToString("") { b -> "%02x".format(b) }
    }
}
