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

/**
 * Owns preset documents and is the only serializer of preset file operations. [default] is built
 * in, never stored, and supplies every value a document is missing or holds in an invalid form.
 */
class PresetManager(
    private val store: PrivateDocumentStore,
    private val preferences: AppPreferences,
    private val reporter: ErrorReporter,
    val default: CameraPreset
) {
    private val mutex = Mutex()

    init {
        require(default.id == DEFAULT_ID && default.recording != null) { "Default preset must include recording options" }
    }

    suspend fun list(): List<CameraPreset> = listOf(default) + mutex.withLock {
        store.listIds().mapNotNull { id ->
            try {
                readDocument(id, operation = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reporter.report(IssueCode.PRESET_UNREADABLE, "readPresetDocument", error)
                null
            }
        }.sortedWith(compareBy<CameraPreset, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id })
    }

    /** Reads a preset to apply it, reporting values that were replaced with defaults. */
    suspend fun read(id: String): CameraPreset =
        if (id == DEFAULT_ID) default else mutex.withLock { readDocument(id, "readPreset") }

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
    suspend fun readLastUsed(): CameraPreset? =
        preferences.lastUsedSettings?.let { decode(it, "readLastUsedSettings") }

    fun saveLastUsed(preset: CameraPreset) {
        preferences.lastUsedSettings = PresetCodec.encode(preset)
    }

    private suspend fun readDocument(id: String, operation: String?): CameraPreset {
        val json = store.read(id) ?: error("Preset no longer exists")
        return decode(json, operation).also { require(it.id == id) { "Preset ID does not match filename" } }
    }

    /** Reports replaced values only for [operation]s that apply the preset, so listing stays quiet. */
    private suspend fun decode(json: String, operation: String?): CameraPreset {
        val decoded = withContext(Dispatchers.Default) { PresetCodec.decode(json, default) }
        if (operation != null && decoded.replacedFields.isNotEmpty()) {
            reporter.report(IssueCode.PRESET_UPGRADED, operation,
                context = mapOf("fields" to decoded.replacedFields.joinToString()))
        }
        return decoded.preset
    }

    companion object {
        const val DEFAULT_ID = "default"

        fun newId(): String = UUID.randomUUID().toString()
    }
}
