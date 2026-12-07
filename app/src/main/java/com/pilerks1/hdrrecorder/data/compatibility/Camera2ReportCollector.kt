package com.pilerks1.hdrrecorder.data.compatibility

import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.util.Range
import com.pilerks1.hdrrecorder.camera.camera2.CameraCapabilitiesReader
import com.pilerks1.hdrrecorder.camera.camera2.CameraMetadata
import com.pilerks1.hdrrecorder.camera.model.Camera2Control
import com.pilerks1.hdrrecorder.camera.model.GammaMode
import com.pilerks1.hdrrecorder.camera.model.formatShutterNanos
import com.pilerks1.hdrrecorder.camera.model.modeName
import com.pilerks1.hdrrecorder.camera.model.trimmedDecimal
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.data.diagnostics.IssueCode
import android.hardware.camera2.CameraCharacteristics as C
import android.hardware.camera2.CameraMetadata as M
import com.pilerks1.hdrrecorder.data.compatibility.CompatibilityStatus as S

internal class Camera2ReportCollector(private val metadata: CameraMetadata, private val reporter: ErrorReporter) {
    private fun <T> read(key: C.Key<T>): T? = try { metadata[key] } catch (error: Exception) {
        reporter.report(IssueCode.CAPABILITY_QUERY, "camera2Metadata", error, mapOf("query" to key.name), notify = false)
        null
    }

    fun collect(cameraId: String): List<CompatibilityTable> {
        val requestKeys = metadata.requestKeys
        val caps = CameraCapabilitiesReader.extractCapabilities(metadata, false)
        val hardware = listOf(
            listOf("Hardware level", read(C.INFO_SUPPORTED_HARDWARE_LEVEL)?.let(::hardwareLevel).orNotReported()),
            listOf("Camera ID", cameraId),
            listOf("Facing", read(C.LENS_FACING)?.let { when (it) {
                C.LENS_FACING_BACK -> "Back"; C.LENS_FACING_FRONT -> "Front"; else -> "External"
            } }.orNotReported()),
            listOf("Physical IDs", metadata.physicalCameraIds.sorted().joinToString().ifEmpty { "—" }),
            listOf("Capabilities", modeNames(read(C.REQUEST_AVAILABLE_CAPABILITIES)) { value -> capabilityNames.getOrNull(value) ?: value.toString() }),
            listOf("Sensor size", read(C.SENSOR_INFO_PHYSICAL_SIZE)?.let { "${it.width} × ${it.height} mm" }.orNotReported()),
            listOf("Pixel dimensions", read(C.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.let { "${it.width} × ${it.height}" }.orNotReported()),
            listOf("Active array", read(C.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { "${it.width()} × ${it.height()} · ${it.left}, ${it.top}" }.orNotReported()),
            listOf("Focal lengths", read(C.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.joinToString { "$it mm" }.orNotReported()),
            listOf("Apertures", read(C.LENS_INFO_AVAILABLE_APERTURES)?.joinToString { "f/$it" }.orNotReported()),
            listOf("Optical stabilization", modeNames(read(C.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)) { if (it == 0) "Off" else if (it == 1) "On" else it.toString() })
        )
        val aeModes = read(C.CONTROL_AE_AVAILABLE_MODES)
        val manualKeys = CaptureRequest.SENSOR_SENSITIVITY in requestKeys &&
            CaptureRequest.SENSOR_EXPOSURE_TIME in requestKeys && CaptureRequest.CONTROL_AE_MODE in requestKeys
        val fullManual = caps.supportsFullManualExposure && aeModes?.contains(M.CONTROL_AE_MODE_OFF) == true && manualKeys
        val isoPriority = Build.VERSION.SDK_INT >= 36 && caps.supportsIsoPriorityAe &&
            CaptureRequest.CONTROL_AE_PRIORITY_MODE in requestKeys && CaptureRequest.SENSOR_SENSITIVITY in requestKeys
        val shutterPriority = Build.VERSION.SDK_INT >= 36 && caps.supportsShutterPriorityAe &&
            CaptureRequest.CONTROL_AE_PRIORITY_MODE in requestKeys && CaptureRequest.SENSOR_EXPOSURE_TIME in requestKeys
        val exposure = buildList {
            if (aeModes?.contains(M.CONTROL_AE_MODE_ON) == true) add(listOf("Auto", "Auto", "Auto"))
            if (fullManual) add(listOf("Manual", "Manual", "Manual"))
            if (isoPriority) add(listOf("ISO priority", "Manual", "Auto"))
            if (shutterPriority) add(listOf("Shutter priority", "Auto", "Manual"))
            if (read(C.CONTROL_AE_LOCK_AVAILABLE) == true) add(listOf("AE lock", "Locked", "Locked"))
        }
        val focus = read(C.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        val evRange = read(C.CONTROL_AE_COMPENSATION_RANGE)
        val evStep = read(C.CONTROL_AE_COMPENSATION_STEP)
        val ev = if (evRange != null && evStep != null) {
            "${decimal(evRange.lower * evStep.toDouble())}…${decimal(evRange.upper * evStep.toDouble())} EV · ${evStep} EV/step · [${evRange.lower}, ${evRange.upper}]"
        } else S.NOT_REPORTED.label
        val ranges = listOf(
            listOf("Zoom", range(caps.zoomRatioRange, "x")),
            listOf("ISO", range(caps.isoRange)),
            listOf("Shutter", shutter(caps.ssRangeNanos)),
            listOf("Post-RAW boost", range(caps.postRawSensitivityBoostRange, "%")),
            listOf("EV", ev),
            listOf("Focus", focus?.let { "0…$it D" +
                (if (it > 0f) " · ∞…${decimal(1.0 / it)} m" else "") }.orNotReported()),
            listOf("Manual AE FPS", caps.fpsRanges.joinToString { "[${it.lower}, ${it.upper}]" }.ifEmpty { S.NOT_REPORTED.label }),
            listOf("Frame duration", caps.maxFrameDurationNanos?.let(::formatShutterNanos).orNotReported()),
            listOf("CCT", range(caps.cctTemperatureRange, "K"))
        )
        val processing = Camera2Control.entries.map { control ->
            listOf(control.title, modeNames(read(control.availableModesKey), control::modeName))
        }.toMutableList()
        processing += listOf("White balance", modeNames(read(C.CONTROL_AWB_AVAILABLE_MODES)) { listOf("Off", "Auto", "Incandescent", "Fluorescent", "Warm fluorescent", "Daylight", "Cloudy daylight", "Twilight", "Shade").getOrNull(it) ?: it.toString() })
        processing += listOf("Tonemapping", modeNames(read(C.TONEMAP_AVAILABLE_TONE_MAP_MODES)) { value -> GammaMode.entries.firstOrNull { it.camera2Value == value }?.displayName ?: value.toString() })
        processing += listOf("Tonemap curve points", caps.maxTonemapCurvePoints?.toString().orNotReported())
        return listOf(
            CompatibilityTable("Hardware", listOf("Field", "Value"), hardware),
            CompatibilityTable("Exposure", listOf("Mode", "ISO", "Shutter"), exposure),
            CompatibilityTable("Ranges", listOf("Control", "Reported range"), ranges),
            CompatibilityTable("Processing", listOf("Setting", "Reported modes"), processing),
            CompatibilityTable("Metering", listOf("Region", "Max regions"), listOf(
                listOf("AF", read(C.CONTROL_MAX_REGIONS_AF)?.toString().orNotReported()),
                listOf("AE", read(C.CONTROL_MAX_REGIONS_AE)?.toString().orNotReported()),
                listOf("AWB", read(C.CONTROL_MAX_REGIONS_AWB)?.toString().orNotReported())
            ))
        )
    }

    private fun hardwareLevel(level: Int): String = when (level) {
        C.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
        C.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
        C.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
        C.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
        C.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
        else -> level.toString()
    }

    private fun modeNames(values: IntArray?, name: (Int) -> String): String =
        values?.joinToString(transform = name)?.ifEmpty { "—" }.orNotReported()

    private fun <T : Comparable<T>> range(value: Range<T>?, unit: String = ""): String =
        value?.let { "${it.lower}…${it.upper}${if (unit.isEmpty()) "" else " $unit"}" }.orNotReported()
    private fun shutter(value: Range<Long>?): String =
        value?.let { "${formatShutterNanos(it.lower)}…${formatShutterNanos(it.upper)}" }.orNotReported()
    private fun decimal(value: Double): String = value.trimmedDecimal(3)
    private fun String?.orNotReported(): String = this ?: S.NOT_REPORTED.label
}

private val capabilityNames = listOf("Backward compatible", "Manual sensor", "Manual post processing", "RAW", "Private reprocessing", "Read sensor settings", "Burst capture", "YUV reprocessing", "Depth output", "Constrained high speed video", "Motion tracking", "Logical multi camera", "Monochrome", "Secure image data", "System camera", "Offline processing", "Ultra high resolution sensor", "Remosaic reprocessing", "Dynamic range ten bit", "Stream use case", "Color space profiles")
