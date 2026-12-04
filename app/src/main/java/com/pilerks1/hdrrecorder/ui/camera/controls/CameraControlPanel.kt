package com.pilerks1.hdrrecorder.ui.camera.controls

import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities

fun availableControlPanels(
    caps: CameraCapabilities?
): List<CameraControlPanel> = buildList {
    add(CameraControlPanel.RESOLUTION)
    if (caps?.hasZoomControl == true) add(CameraControlPanel.ZOOM)
    if (caps?.hasManualShutterControl == true) add(CameraControlPanel.SHUTTER)
    if (caps?.hasManualIsoControl == true) add(CameraControlPanel.ISO)
    // The EV pane also hosts the low-light boost button; both need the reported EV range and step.
    if ((caps?.hasExposureCompensationControl == true || caps?.supportsLowLightBoost == true) &&
        caps.evRange != null && caps.evStep != null
    ) add(CameraControlPanel.EXPOSURE_COMPENSATION)
    if (caps?.hasManualFocusControl == true) add(CameraControlPanel.FOCUS)
    if (caps?.supportsCCT == true) {
        add(CameraControlPanel.WHITE_BALANCE)
        add(CameraControlPanel.TINT)
    }
}

/** Every translucent panel that can be opened from the secondary-control rail. */
enum class CameraControlPanel(val gridLabel: String) {
    RESOLUTION("RES"),
    ZOOM("ZOM"),
    ISO("ISO"),
    SHUTTER("SS"),
    EXPOSURE_COMPENSATION("EV"),
    FOCUS("FOC"),
    WHITE_BALANCE("WB"),
    TINT("TINT")
}
