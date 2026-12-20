package com.bhojnify.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuditEntryTest {
    @Test
    fun `audit entries form a tamper evident chain`() {
        val before = MessState.defaultInitialState()
        val after = before.copy(profile = before.profile.copy(messName = "My Mess"))
        val entry = AuditSecurity.append(emptyList(), before, after)
        assertTrue(AuditSecurity.verifyChain(listOf(entry)))
        assertFalse(AuditSecurity.verifyChain(listOf(entry.copy(details = "changed"))))
    }

    @Test
    fun `audit password defaults to mess name and can be verified`() {
        val password = AuditSecurity.hashPassword(AuditSecurity.defaultPassword("My Mess"))
        assertTrue(AuditSecurity.verifyPassword("My Mess", password))
        assertFalse(AuditSecurity.verifyPassword("wrong", password))
    }
}
