package com.pilerks1.hdrrecorder.data.presets

import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.data.diagnostics.IssueCode
import com.pilerks1.hdrrecorder.data.storage.AppPreferences
import com.pilerks1.hdrrecorder.data.storage.PrivateDocumentStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/** Owns preset documents and is the only serializer of preset file operations. [DEFAULT] is built in and never stored. */
class PresetManager(
    private val store: PrivateDocumentStore,
    private val preferences: AppPreferences,
    private val reporter: ErrorReporter
) {
    private val mutex = Mutex()

    suspend fun list(): List<CameraPreset> = listOf(DEFAULT) + mutex.withLock {
        store.listIds().mapNotNull { id ->
            try {
                readDocument(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reporter.report(IssueCode.PRESET_UNREADABLE, "readPresetDocument", error)
                null
            }
        }.sortedWith(compareBy<CameraPreset, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id })
    }

    suspend fun read(id: String): CameraPreset = if (id == DEFAULT_ID) DEFAULT else mutex.withLock { readDocument(id) }

    /** New presets always receive a fresh UUID from [newId]; updates must target an existing file. */
    suspend fun save(preset: CameraPreset, create: Boolean = false) = mutex.withLock {
        require(presetNameError(preset.name) == null && preset.name == preset.name.trim()) { "Enter a preset name" }
        if (!create) require(store.exists(preset.id)) { "Preset no longer exists" }
        store.write(preset.id, PresetCodec.encode(preset))
    }

    suspend fun delete(id: String) = mutex.withLock { store.delete(id) }

    /**
     * The live settings of the last session in preset form: id and name are the selected preset's,
     * and recording controls are present only when that session had Save Recording Options on.
     */
    suspend fun readLastUsed(): CameraPreset? = preferences.lastUsedSettings?.let {
        withContext(Dispatchers.Default) { PresetCodec.decode(it) }
    }

    fun saveLastUsed(preset: CameraPreset) {
        preferences.lastUsedSettings = PresetCodec.encode(preset)
    }

    private suspend fun readDocument(id: String): CameraPreset {
        val json = store.read(id) ?: error("Preset no longer exists")
        return withContext(Dispatchers.Default) {
            PresetCodec.decode(json).also { require(it.id == id) { "Preset ID does not match filename" } }
        }
    }

    companion object {
        const val DEFAULT_ID = "default"
        val DEFAULT = CameraPreset(DEFAULT_ID, "Default", PresetSettings(), recording = PresetRecordingControls())

        fun newId(): String = UUID.randomUUID().toString()
    }
}
