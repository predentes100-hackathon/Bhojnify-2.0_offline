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
    /** The log is rewritten on every save; keep it bounded so the state file doesn't grow forever. */
    const val MAX_ENTRIES = 500

    fun trimmed(entries: List<AuditEntry>): List<AuditEntry> = entries.takeLast(MAX_ENTRIES)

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

    /** Verifies the retained window. After trimming, the first entry links to a dropped one, so it anchors the chain. */
    fun verifyChain(entries: List<AuditEntry>): Boolean {
        var previous = entries.firstOrNull()?.previousHash ?: "GENESIS"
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
        // Lists are summarised per item (added/removed/edited) instead of dumping the whole list on every save.
        fun <T> list(label: String, old: List<T>, new: List<T>, id: (T) -> String, name: (T) -> String) {
            if (old == new) return
            val oldById = old.associateBy(id)
            val newById = new.associateBy(id)
            val added = new.filter { id(it) !in oldById }.map(name)
            val removed = old.filter { id(it) !in newById }.map(name)
            val edited = new.filter { item -> oldById[id(item)]?.let { it != item } == true }.map(name)
            val parts = buildList {
                if (added.isNotEmpty()) add("added ${added.joinToString()}")
                if (removed.isNotEmpty()) add("removed ${removed.joinToString()}")
                if (edited.isNotEmpty()) add("edited ${edited.joinToString()}")
            }
            if (parts.isNotEmpty()) changes += "$label: ${parts.joinToString(", ")}"
        }
        changed("profile", before.profile, after.profile)
        changed("policies", before.policies, after.policies)
        list("customers", before.customers, after.customers, { it.id }) { it.name }
        list("leaves", before.leaves, after.leaves, { it.id }) { "${it.from}..${it.to ?: "open"} ${it.status}" }
        list("payments", before.payments, after.payments, { it.id }) { "₹${it.amount} ${it.method} ${it.date}" }
        list("inventory", before.inventory, after.inventory, { it.id }) { it.name }
        list("menus", before.menus, after.menus, { it.id }) { "${it.day} ${it.meal} ${it.dish}" }
        list("staff", before.staff, after.staff, { it.id }) { it.name }
        list("expenses", before.expenses, after.expenses, { it.id }) { "₹${it.amount} ${it.category} ${it.date}" }
        list("reminders", before.reminders, after.reminders, { it.id }) { it.title }
        changed("language", before.language, after.language)
        changed("onboardingComplete", before.onboardingComplete, after.onboardingComplete)
        if (before.auditPasswordHash != after.auditPasswordHash) changes += "audit password changed"
        return changes.joinToString("; ").ifBlank { "No user-visible fields changed" }.take(2000)
    }

    private fun render(value: Any?): String = value.toString().replace("\n", " ").take(500)
}
