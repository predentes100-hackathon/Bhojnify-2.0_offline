package com.bhojnify.core.model

import com.bhojnify.core.service.LeaveRules

object StateMigrations {
    const val CURRENT_VERSION = 2

    fun migrate(raw: MessState): MessState {
        require(raw.schemaVersion in 0..CURRENT_VERSION) { "Unsupported state schema version: ${raw.schemaVersion}" }
        var state = raw
        if (state.schemaVersion < 2) {
            // v1 extended expiry on approval but did not record it. Treat approved, closed leaves as already
            // applied so later edits/declines adjust by the difference instead of extending a second time.
            state = state.copy(leaves = state.leaves.map { it.copy(appliedExtensionDays = LeaveRules.extensionDays(it)) })
        }
        return state.copy(
            schemaVersion = CURRENT_VERSION,
            auditLog = state.auditLog.takeLast(AuditSecurity.MAX_ENTRIES)
        )
    }
}
