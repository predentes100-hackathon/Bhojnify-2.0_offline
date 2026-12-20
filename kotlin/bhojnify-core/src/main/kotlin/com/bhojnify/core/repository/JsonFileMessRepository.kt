package com.bhojnify.core.repository

import com.bhojnify.core.model.MessState
import com.bhojnify.core.model.StateMigrations
import com.bhojnify.core.model.AuditSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class JsonFileMessRepository(
    private val storageFile: File
) : MessRepository {

    private val mutex = Mutex()
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val recoveryMessage = MutableStateFlow<String?>(null)
    private val _stateFlow = MutableStateFlow(loadInitial())
    override val stateFlow: StateFlow<MessState> = _stateFlow.asStateFlow()
    private val _persistError = MutableStateFlow<String?>(null)
    override val persistError: StateFlow<String?> = _persistError.asStateFlow()
    private var lastState: MessState = _stateFlow.value

    private fun loadInitial(): MessState {
        return try {
            if (storageFile.exists()) {
                val content = storageFile.readText(Charsets.UTF_8)
                StateMigrations.migrate(json.decodeFromString<MessState>(content))
            } else {
                MessState.defaultInitialState()
            }
        } catch (e: Exception) {
            System.err.println("State parsing failed! Corrupt file preserved.")
            val corrupt = File(storageFile.parentFile, "${storageFile.name}.corrupt-${System.currentTimeMillis()}")
            runCatching { storageFile.copyTo(corrupt, overwrite = false) }
            val candidates = listOf(File(storageFile.parentFile, "${storageFile.name}.bak")) +
                (File(storageFile.parentFile, "backups").listFiles()?.sortedByDescending { it.lastModified() }?.toList() ?: emptyList())
            val recovered = candidates.firstNotNullOfOrNull { candidate ->
                runCatching { StateMigrations.migrate(json.decodeFromString<MessState>(candidate.readText(Charsets.UTF_8))) }.getOrNull()
            }
            if (recovered != null) recoveryMessage.value = "Your data file was damaged; restored from backup"
            else recoveryMessage.value = "Your data file could not be restored; a copy is saved"
            recovered ?: MessState.defaultInitialState()
        }
    }

    override suspend fun getState(): MessState = mutex.withLock {
        _stateFlow.value
    }

    override suspend fun saveState(state: MessState) {
        mutex.withLock {
            if (persistToFile(state)) {
                _stateFlow.value = state
                lastState = state
            }
        }
    }

    override suspend fun updateState(transform: (MessState) -> MessState): MessState = mutex.withLock {
        val previous = _stateFlow.value
        val transformed = transform(previous)
        val updated = withAudit(previous, transformed)
        if (persistToFile(updated)) {
            _stateFlow.value = updated
            lastState = updated
            updated
        } else _stateFlow.value
    }

    override suspend fun resetToDefault(): MessState = mutex.withLock {
        val defaultState = MessState.defaultInitialState()
        if (persistToFile(defaultState)) {
            _stateFlow.value = defaultState
            lastState = defaultState
            defaultState
        } else _stateFlow.value
    }

    private suspend fun persistToFile(state: MessState): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        try {
            storageFile.parentFile?.mkdirs()
            val persistedState = state.copy(attendance = emptyList())
            val text = json.encodeToString(MessState.serializer(), persistedState)
            val tempFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            java.io.FileOutputStream(tempFile).use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            if (storageFile.exists()) {
                storageFile.copyTo(File(storageFile.parentFile, "${storageFile.name}.bak"), overwrite = true)
            }
            val backupDir = File(storageFile.parentFile, "backups").apply { mkdirs() }
            val snapshot = File(backupDir, "messmate_${java.time.LocalDate.now()}.json")
            tempFile.copyTo(snapshot, overwrite = true)
            backupDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(7)?.forEach { it.delete() }
            runCatching {
                Files.move(tempFile.toPath(), storageFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.getOrElse {
                Files.move(tempFile.toPath(), storageFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            _persistError.value = null
            true
        } catch (e: Exception) {
            _persistError.value = "Could not save, free up storage and retry"
            false
        } finally {
            runCatching { File(storageFile.parentFile, "${storageFile.name}.tmp").delete() }
        }
    }

    private fun withAudit(previous: MessState, candidate: MessState): MessState {
        val passwordHash = candidate.auditPasswordHash
            ?: AuditSecurity.hashPassword(AuditSecurity.defaultPassword(candidate.profile.messName))
        val changed = candidate.copy(auditLog = emptyList(), auditPasswordHash = null) != previous.copy(auditLog = emptyList(), auditPasswordHash = null)
        return if (changed) candidate.copy(auditLog = AuditSecurity.trimmed(previous.auditLog + AuditSecurity.append(previous.auditLog, previous, candidate)), auditPasswordHash = passwordHash)
        else candidate.copy(auditLog = previous.auditLog, auditPasswordHash = previous.auditPasswordHash ?: passwordHash)
    }

    override val recoveryNotice: StateFlow<String?> get() = recoveryMessage.asStateFlow()
    override fun clearRecoveryNotice() { recoveryMessage.value = null }

    override suspend fun retryPersist(): Boolean {
        mutex.withLock { persistToFile(lastState) }
        return _persistError.value == null
    }
}
