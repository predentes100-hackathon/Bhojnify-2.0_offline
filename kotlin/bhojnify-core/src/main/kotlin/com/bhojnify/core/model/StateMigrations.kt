package com.bhojnify.core.model

object StateMigrations {
    const val CURRENT_VERSION = 1

    fun migrate(raw: MessState): MessState {
        require(raw.schemaVersion in 0..CURRENT_VERSION) { "Unsupported state schema version: ${raw.schemaVersion}" }
        return raw.copy(schemaVersion = CURRENT_VERSION)
    }
}
