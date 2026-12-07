package com.pilerks1.hdrrecorder.data.presets

import android.util.Range
import com.pilerks1.hdrrecorder.camera.model.Bitrate
import com.pilerks1.hdrrecorder.camera.model.Camera2Control
import com.pilerks1.hdrrecorder.camera.model.Camera2ModeOverride
import com.pilerks1.hdrrecorder.camera.model.Camera2Settings
import com.pilerks1.hdrrecorder.camera.model.CameraControlValues
import com.pilerks1.hdrrecorder.camera.model.GammaCurve
import com.pilerks1.hdrrecorder.camera.model.GammaMode
import com.pilerks1.hdrrecorder.camera.model.GammaPreset
import com.pilerks1.hdrrecorder.camera.model.GammaSettings
import com.pilerks1.hdrrecorder.camera.model.PreviewDynamicRange
import com.pilerks1.hdrrecorder.camera.model.PreviewSettings
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import com.pilerks1.hdrrecorder.camera.model.Resolution
import com.pilerks1.hdrrecorder.camera.model.StorageIdentified
import com.pilerks1.hdrrecorder.camera.model.VideoEncoding
import com.pilerks1.hdrrecorder.camera.model.fromStorageId
import com.pilerks1.hdrrecorder.data.storage.nullable
import com.pilerks1.hdrrecorder.data.storage.putNullable
import org.json.JSONObject

/**
 * Version 1. Only the version, id, and name are required. A missing or invalid value takes the
 * default preset's value and is named in [Decoded.replacedFields]; linked values (a manual toggle
 * and its value) fall back together. Unknown keys are ignored, and saving rewrites the whole
 * document, so a key must never be reused with a new meaning: add a new key instead.
 * Device support is not checked here; state reconciliation handles it once capabilities are known.
 */
internal object PresetCodec {
    private const val SCHEMA_VERSION = 1

    class Decoded(val preset: CameraPreset, val replacedFields: List<String>)

    fun encode(preset: CameraPreset): String = JSONObject().apply {
        put("schemaVersion", SCHEMA_VERSION)
        put("id", preset.id)
        put("name", preset.name)
        put("saveRecordingOptions", preset.saveRecordingOptions)
        put("saveStorageLocation", preset.saveStorageLocation)
        put("settings", encodeSettings(preset.settings))
        preset.recording?.let { put("recording", encodeRecording(it)) }
        if (preset.saveStorageLocation) putNullable("storageUri", preset.storageUri)
    }.toString(2)

    /** [defaults] must include recording controls. */
    fun decode(text: String, defaults: CameraPreset): Decoded {
        val json = JSONObject(text)
        require(json.get("schemaVersion") == SCHEMA_VERSION) { "Unsupported preset version" }
        val root = Fields(json, "", mutableListOf())
        val saveRecording = root.field("saveRecordingOptions", defaults.saveRecordingOptions, JSONObject::getBoolean)
        val saveStorage = root.field("saveStorageLocation", defaults.saveStorageLocation, JSONObject::getBoolean)
        val preset = CameraPreset(
            id = json.getString("id"),
            name = json.getString("name"),
            settings = decodeSettings(root.section("settings"), defaults.settings),
            saveStorageLocation = saveStorage,
            recording = if (saveRecording) decodeRecording(root.section("recording"), requireNotNull(defaults.recording)) else null,
            storageUri = if (saveStorage) root.field("storageUri", null) { nullable(it, JSONObject::getString) } else null
        )
        return Decoded(preset, root.replaced)
    }

    // --- Field reading ---

    /** One JSON object of a document; failed reads take defaults and record their dotted names. */
    private class Fields(private val json: JSONObject, private val path: String, val replaced: MutableList<String>) {

        /** A missing key, wrong type, unknown identifier, or failed check takes [default]. */
        fun <T> field(key: String, default: T, read: JSONObject.(String) -> T): T = group(key, default) { read(key) }

        /** Reads linked values together; any failure replaces them all with [default]. */
        fun <T> group(name: String, default: T, read: JSONObject.() -> T): T = try {
            json.read()
        } catch (_: Exception) {
            replaced += path + name
            default
        }

        /** A missing object is named once; its fields then take defaults without being named again. */
        fun section(key: String): Fields {
            val child = json.optJSONObject(key) ?: return Fields(JSONObject(), "", mutableListOf())
                .also { replaced += path + key }
            return Fields(child, "$path$key.", replaced)
        }
    }

    private inline fun <reified T> JSONObject.storageId(key: String): T where T : Enum<T>, T : StorageIdentified =
        requireNotNull(fromStorageId<T>(getString(key)))

    private fun JSONObject.putRange(key: String, range: Range<Int>?) =
        putNullable(key, range?.let { JSONObject().put("lower", it.lower).put("upper", it.upper) })

    /** A positive range, or null. */
    private fun JSONObject.range(key: String): Range<Int>? =
        nullable(key, JSONObject::getJSONObject)?.let { Range(it.getInt("lower"), it.getInt("upper")) }
            ?.also { require(it.lower > 0) }

    /** A manual toggle and its value: the value must pass [valid] when present and exist when manual. */
    private fun <T : Any> JSONObject.manual(
        toggle: String,
        value: String,
        read: JSONObject.(String) -> T,
        valid: (T) -> Boolean
    ): Pair<Boolean, T?> {
        val isManual = getBoolean(toggle)
        val current = nullable(value, read)
        require(current?.let(valid) ?: !isManual)
        return isManual to current
    }

    // --- Settings ---

    private fun encodeSettings(value: PresetSettings) = JSONObject().apply {
        putNullable("videoCodec", value.videoCodec)
        putNullable("audioCodec", value.audioCodec)
        put("audioBitrate", value.audioBitrate)
        put("videoBitDepth", value.videoBitDepth)
        put("encoding", value.encoding.storageId)
        put("bitrate", value.bitrate)
        put("isStabilizationEnabled", value.isStabilizationEnabled)
        put("isForceDisplaySdrEnabled", value.isForceDisplaySdrEnabled)
        put("isRespectDisplayCutoutsEnabled", value.isRespectDisplayCutoutsEnabled)
        put("isExtendManualRangesEnabled", value.isExtendManualRangesEnabled)
        put("isWaitToLockAeEnabled", value.isWaitToLockAeEnabled)
        put("gamma", JSONObject().apply {
            put("mode", value.gammaSettings.mode.name)
            put("value", value.gammaSettings.value.toDouble())
            put("curve", value.gammaSettings.curve.storageId)
            put("preset", value.gammaSettings.preset.name)
            put("aeGreyPoint", value.gammaSettings.aeGreyPoint.toDouble())
            put("maxBrightnessNits", value.gammaSettings.maxBrightnessNits)
            put("isSkewTonemapPointsEnabled", value.gammaSettings.isSkewTonemapPointsEnabled)
            put("isBt2390Enabled", value.gammaSettings.isBt2390Enabled)
        })
        put("preview", JSONObject().apply {
            putRange("frameRate", value.previewSettings.frameRate)
            putNullable("dynamicRange", value.previewSettings.dynamicRange?.storageId)
        })
        put("camera2", JSONObject().apply {
            Camera2Control.entries.forEach { control ->
                val override = value.camera2Settings[control]
                put(control.name, JSONObject().put("enabled", override.enabled).apply {
                    putNullable("mode", override.mode)
                })
            }
        })
    }

    private fun decodeSettings(fields: Fields, defaults: PresetSettings) = PresetSettings(
        videoCodec = fields.field("videoCodec", defaults.videoCodec) { nullable(it, JSONObject::getString) },
        audioCodec = fields.field("audioCodec", defaults.audioCodec) { nullable(it, JSONObject::getString) },
        audioBitrate = fields.field("audioBitrate", defaults.audioBitrate) {
            getString(it).also { value -> require(Bitrate.isValidAudio(value)) }
        },
        videoBitDepth = fields.field("videoBitDepth", defaults.videoBitDepth) {
            getInt(it).also { value -> require(value == 8 || value == 10) }
        },
        encoding = fields.field("encoding", defaults.encoding) { storageId<VideoEncoding>(it) },
        bitrate = fields.field("bitrate", defaults.bitrate) { getString(it).also { value -> require(Bitrate.isValid(value)) } },
        isStabilizationEnabled = fields.field("isStabilizationEnabled", defaults.isStabilizationEnabled, JSONObject::getBoolean),
        isForceDisplaySdrEnabled = fields.field("isForceDisplaySdrEnabled", defaults.isForceDisplaySdrEnabled, JSONObject::getBoolean),
        isRespectDisplayCutoutsEnabled = fields.field("isRespectDisplayCutoutsEnabled",
            defaults.isRespectDisplayCutoutsEnabled, JSONObject::getBoolean),
        isExtendManualRangesEnabled = fields.field("isExtendManualRangesEnabled",
            defaults.isExtendManualRangesEnabled, JSONObject::getBoolean),
        isWaitToLockAeEnabled = fields.field("isWaitToLockAeEnabled", defaults.isWaitToLockAeEnabled, JSONObject::getBoolean),
        gammaSettings = decodeGamma(fields.section("gamma"), defaults.gammaSettings),
        previewSettings = fields.section("preview").let { preview ->
            PreviewSettings(
                frameRate = preview.field("frameRate", defaults.previewSettings.frameRate) { range(it) },
                dynamicRange = preview.field("dynamicRange", defaults.previewSettings.dynamicRange) {
                    nullable(it, JSONObject::getString)?.let { id -> requireNotNull(fromStorageId<PreviewDynamicRange>(id)) }
                }
            )
        },
        camera2Settings = fields.section("camera2").let { camera2 ->
            Camera2Settings(Camera2Control.entries.associateWith { control ->
                camera2.field(control.name, defaults.camera2Settings[control]) { key ->
                    val entry = getJSONObject(key)
                    Camera2ModeOverride(entry.getBoolean("enabled"), entry.nullable("mode", JSONObject::getInt))
                        .also { require(!it.enabled || it.mode != null) }
                }
            })
        }
    )

    /** Each value is checked against the GammaSettings rules, so construction cannot fail. */
    private fun decodeGamma(fields: Fields, defaults: GammaSettings): GammaSettings {
        val curve = fields.field("curve", defaults.curve) { storageId<GammaCurve>(it) }
        return GammaSettings(
            mode = fields.field("mode", defaults.mode) { GammaMode.valueOf(getString(it)) },
            value = fields.field("value", defaults.value) {
                getDouble(it).toFloat().also { value -> require(value.isFinite() && value > 0f) }
            },
            curve = curve,
            preset = fields.field("preset", defaults.preset) { GammaPreset.valueOf(getString(it)) },
            // A missing grey point follows the curve, as it does when GammaSettings is built.
            aeGreyPoint = fields.field("aeGreyPoint", curve.defaultAeGreyPoint) {
                getDouble(it).toFloat().also { value -> require(value in GammaSettings.AE_GREY_RANGE) }
            },
            maxBrightnessNits = fields.field("maxBrightnessNits", defaults.maxBrightnessNits) {
                getInt(it).also { value -> require(value in GammaSettings.MAX_BRIGHTNESS_RANGE) }
            },
            isSkewTonemapPointsEnabled = fields.field("isSkewTonemapPointsEnabled",
                defaults.isSkewTonemapPointsEnabled, JSONObject::getBoolean),
            isBt2390Enabled = fields.field("isBt2390Enabled", defaults.isBt2390Enabled, JSONObject::getBoolean)
        )
    }

    // --- Recording controls ---

    private fun encodeRecording(value: PresetRecordingControls) = JSONObject().apply {
        val controls = value.controls
        put("selectedFps", value.selectedFps)
        put("selectedResolution", value.selectedResolution.storageId)
        put("selectedAspectRatio", value.selectedAspectRatio.storageId)
        put("zoomRatio", value.zoomRatio.toDouble())
        put("isManualIso", controls.isManualIso)
        putNullable("isoValue", controls.isoValue)
        put("isManualPostRawSensitivity", controls.isManualPostRawSensitivity)
        putNullable("postRawSensitivityBoost", controls.postRawSensitivityBoost)
        put("isManualSs", controls.isManualSs)
        putNullable("ssValueNanos", controls.ssValueNanos)
        put("isManualEv", controls.isManualEv)
        put("evValueIndex", controls.evValueIndex)
        put("isLowLightBoostEnabled", controls.isLowLightBoostEnabled)
        put("isManualFocus", controls.isManualFocus)
        putNullable("focusDistanceDiopters", controls.focusDistanceDiopters)
        put("isManualWb", controls.isManualWb)
        putNullable("wbTemp", controls.wbTemp)
        putNullable("wbTint", controls.wbTint)
        put("isManualFps", controls.isManualFps)
        putRange("fpsRange", controls.fpsRange)
    }

    private fun decodeRecording(fields: Fields, defaults: PresetRecordingControls): PresetRecordingControls {
        val controls = defaults.controls
        val iso = fields.group("iso", controls.isManualIso to controls.isoValue) {
            manual("isManualIso", "isoValue", JSONObject::getInt) { it > 0 }
        }
        val postRaw = fields.group("postRawSensitivity", controls.isManualPostRawSensitivity to controls.postRawSensitivityBoost) {
            manual("isManualPostRawSensitivity", "postRawSensitivityBoost", JSONObject::getInt) { it > 0 }
        }
        val shutter = fields.group("shutter", controls.isManualSs to controls.ssValueNanos) {
            manual("isManualSs", "ssValueNanos", JSONObject::getLong) { it > 0 }
        }
        val focus = fields.group("focus", controls.isManualFocus to controls.focusDistanceDiopters) {
            manual("isManualFocus", "focusDistanceDiopters", { getDouble(it).toFloat() }) { it.isFinite() && it >= 0f }
        }
        val fps = fields.group("fps", controls.isManualFps to controls.fpsRange) {
            manual("isManualFps", "fpsRange", { range(it)!! }) { true }
        }
        val whiteBalance = fields.group("whiteBalance", Triple(controls.isManualWb, controls.wbTemp, controls.wbTint)) {
            val (isManual, temperature) = manual("isManualWb", "wbTemp", JSONObject::getInt) { it > 0 }
            val tint = nullable("wbTint", JSONObject::getInt)
            require(!isManual || tint != null)
            Triple(isManual, temperature, tint)
        }
        return PresetRecordingControls(
            selectedFps = fields.field("selectedFps", defaults.selectedFps) { getInt(it).also { value -> require(value > 0) } },
            selectedResolution = fields.field("selectedResolution", defaults.selectedResolution) { storageId<Resolution>(it) },
            selectedAspectRatio = fields.field("selectedAspectRatio", defaults.selectedAspectRatio) {
                storageId<RecordingAspectRatio>(it)
            },
            zoomRatio = fields.field("zoomRatio", defaults.zoomRatio) {
                getDouble(it).toFloat().also { value -> require(value.isFinite() && value > 0f) }
            },
            controls = CameraControlValues(
                isManualIso = iso.first,
                isoValue = iso.second,
                isManualPostRawSensitivity = postRaw.first,
                postRawSensitivityBoost = postRaw.second,
                isManualSs = shutter.first,
                ssValueNanos = shutter.second,
                isManualEv = fields.field("isManualEv", controls.isManualEv, JSONObject::getBoolean),
                evValueIndex = fields.field("evValueIndex", controls.evValueIndex, JSONObject::getInt),
                isLowLightBoostEnabled = fields.field("isLowLightBoostEnabled", controls.isLowLightBoostEnabled, JSONObject::getBoolean),
                isManualFocus = focus.first,
                focusDistanceDiopters = focus.second,
                isManualWb = whiteBalance.first,
                wbTemp = whiteBalance.second,
                wbTint = whiteBalance.third,
                isManualFps = fps.first,
                fpsRange = fps.second
            )
        )
    }
}
