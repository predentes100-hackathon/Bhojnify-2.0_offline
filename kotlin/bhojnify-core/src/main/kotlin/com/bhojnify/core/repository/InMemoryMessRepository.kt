package com.bhojnify.core.repository

import com.bhojnify.core.model.MessState
import com.bhojnify.core.model.AuditSecurity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class InMemoryMessRepository(
    initialState: MessState = MessState.defaultInitialState()
) : MessRepository {

    override val persistError: StateFlow<String?> = kotlinx.coroutines.flow.MutableStateFlow(null)

    private val mutex = Mutex()
    private val _stateFlow = MutableStateFlow(initialState)
    override val stateFlow: StateFlow<MessState> = _stateFlow.asStateFlow()

    override suspend fun getState(): MessState = mutex.withLock {
        _stateFlow.value
    }

    override suspend fun saveState(state: MessState) {
        mutex.withLock {
            _stateFlow.value = state
        }
    }

    override suspend fun updateState(transform: (MessState) -> MessState): MessState = mutex.withLock {
        val previous = _stateFlow.value
        val transformed = transform(previous)
        val changed = transformed.copy(auditLog = emptyList(), auditPasswordHash = null) != previous.copy(auditLog = emptyList(), auditPasswordHash = null)
        val updated = if (changed) transformed.copy(auditLog = AuditSecurity.trimmed(previous.auditLog + AuditSecurity.append(previous.auditLog, previous, transformed)), auditPasswordHash = transformed.auditPasswordHash ?: AuditSecurity.hashPassword(AuditSecurity.defaultPassword(transformed.profile.messName))) else transformed.copy(auditLog = previous.auditLog, auditPasswordHash = previous.auditPasswordHash ?: transformed.auditPasswordHash ?: AuditSecurity.hashPassword(AuditSecurity.defaultPassword(transformed.profile.messName)))
        _stateFlow.value = updated
        updated
    }

    override suspend fun resetToDefault(): MessState = mutex.withLock {
        val defaultState = MessState.defaultInitialState()
        _stateFlow.value = defaultState
        defaultState
    }

    override suspend fun retryPersist(): Boolean = true
}
