package com.bhojnify.core.model

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.time.OffsetDateTime

@Serializable
data class AuditEntry(
    val id: String,
    val timestamp: String,
    val action: String,
    val details: String,
    val previousHash: String,
    val hash: String
)

object AuditSecurity {
    fun defaultPassword(messName: String): String = messName.trim().ifBlank { "Bhojnify" }

    fun hashPassword(password: String): String = sha256(password)

    fun verifyPassword(password: String, storedHash: String): Boolean =
        MessageDigest.isEqual(hashPassword(password).toByteArray(), storedHash.toByteArray())

    fun append(previous: List<AuditEntry>, before: MessState, after: MessState): AuditEntry {
        val previousHash = previous.lastOrNull()?.hash ?: "GENESIS"
        val details = AuditDiff.describe(before, after)
        val timestamp = OffsetDateTime.now().toString()
        val id = java.util.UUID.randomUUID().toString()
        val hash = sha256(listOf(id, timestamp, "STATE_CHANGE", details, previousHash).joinToString("|"))
        return AuditEntry(id, timestamp, "STATE_CHANGE", details, previousHash, hash)
    }

    fun verifyChain(entries: List<AuditEntry>): Boolean {
        var previous = "GENESIS"
        return entries.all { entry ->
            val expected = sha256(listOf(entry.id, entry.timestamp, entry.action, entry.details, entry.previousHash).joinToString("|"))
            val valid = entry.previousHash == previous && entry.hash == expected
            previous = entry.hash
            valid
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

private object AuditDiff {
    fun describe(before: MessState, after: MessState): String {
        val changes = mutableListOf<String>()
        fun changed(label: String, old: Any?, new: Any?) {
            if (old != new) changes += "$label: ${render(old)} -> ${render(new)}"
        }
        changed("profile", before.profile, after.profile)
        changed("policies", before.policies, after.policies)
        changed("customers", before.customers, after.customers)
        changed("leaves", before.leaves, after.leaves)
        changed("payments", before.payments, after.payments)
        changed("inventory", before.inventory, after.inventory)
        changed("menus", before.menus, after.menus)
        changed("staff", before.staff, after.staff)
        changed("expenses", before.expenses, after.expenses)
        changed("reminders", before.reminders, after.reminders)
        changed("language", before.language, after.language)
        changed("onboardingComplete", before.onboardingComplete, after.onboardingComplete)
        if (before.auditPasswordHash != after.auditPasswordHash) changes += "audit password changed"
        return changes.joinToString("; ").ifBlank { "No user-visible fields changed" }.take(12000)
    }

    private fun render(value: Any?): String = value.toString().replace("\n", " ").take(3500)
}
