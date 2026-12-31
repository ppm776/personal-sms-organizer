package com.personalsmsorganizer.core

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object MessageFingerprint {
    fun create(
        address: String,
        timestamp: Long,
        direction: MessageDirection,
        body: String
    ): String {
        val normalizedAddress = address.trim().lowercase()
        val normalizedBody = body.trim().replace(Regex("\\s+"), " ").lowercase()
        val bodyHash = sha256(normalizedBody)
        return sha256("$normalizedAddress|$timestamp|${direction.name}|$bodyHash")
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
