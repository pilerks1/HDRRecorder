package com.pilerks1.hdrrecorder.ui.camera.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import kotlin.math.roundToInt

private enum class CameraSlot {
    STATS,
    PREVIEW,
    SECONDARY_CONTROLS,
    EXPANDED_PANEL,
    PRIMARY_ACTIONS,
    MANUAL_RESET,
    LOW_LIGHT_BOOST_INDICATOR
}

data class PanelThicknessSpec(
    val activeThicknessPx: Float,
    val maximumThicknessPx: Float
)

/**
 * Sizes the stats rail first, then places every camera surface from one geometry spec.
 * [statsSize] is a pure measurement, so candidate stats bounds are compared without composing
 * the rail more than once.
 */
@Composable
fun CameraSlotsLayout(
    aspectRatio: RecordingAspectRatio,
    secondaryButtonCount: Int,
    cutoutInsets: EdgeInsets,
    panelThickness: (AxisSpec) -> PanelThicknessSpec,
    statsSize: (axis: AxisSpec, maxWidth: Int, maxHeight: Int) -> IntSize,
    stats: @Composable (AxisSpec, Int, Int) -> Unit,
    preview: @Composable (CameraLayoutSpec) -> Unit,
    secondaryControls: @Composable (CameraLayoutSpec) -> Unit,
    expandedPanel: @Composable (CameraLayoutSpec) -> Unit,
    primaryActions: @Composable (CameraLayoutSpec) -> Unit,
    manualReset: @Composable (CameraLayoutSpec) -> Unit,
    lowLightBoostIndicator: @Composable (CameraLayoutSpec) -> Unit,
    modifier: Modifier = Modifier,
    showExpandedPanel: Boolean = true,
    showManualReset: Boolean = true,
    showLowLightBoost: Boolean = true
) {
    val compositions = remember { CameraSlotCompositions() }
    SubcomposeLayout(modifier = modifier) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        check(width != Constraints.Infinity && height != Constraints.Infinity)

        val axis = CameraLayoutCalculator.axisFor(width, height)
        val panelThicknessSpec = panelThickness(axis)
        val safeWidth = (
            width - cutoutInsets.left.roundToInt() - cutoutInsets.right.roundToInt()
            ).coerceAtLeast(0)
        val safeHeight = (
            height - cutoutInsets.top.roundToInt() - cutoutInsets.bottom.roundToInt()
            ).coerceAtLeast(0)
        val safeStatsSize = statsSize(axis, safeWidth, safeHeight)

        fun calculate(statsWidth: Int, statsHeight: Int) = CameraLayoutCalculator.calculate(
                widthPx = width,
                heightPx = height,
                density = density,
                aspectRatio = aspectRatio,
                secondaryButtonCount = secondaryButtonCount,
                statsWidthPx = statsWidth,
                statsHeightPx = statsHeight,
                activePanelThicknessPx = panelThicknessSpec.activeThicknessPx,
                maximumPanelThicknessPx = panelThicknessSpec.maximumThicknessPx,
                cutoutInsets = cutoutInsets
            )

        val safeSpec = calculate(safeStatsSize.width, safeStatsSize.height)
        val useFullscreenStats = safeSpec.mode == CameraLayoutMode.SHRUNK &&
            (safeWidth != width || safeHeight != height)
        val fullscreenSpec = if (useFullscreenStats) {
            val fullscreenStatsSize = statsSize(axis, width, height)
            calculate(fullscreenStatsSize.width, fullscreenStatsSize.height)
                .takeIf { it.mode == CameraLayoutMode.SHRUNK }
        } else null
        val spec = fullscreenSpec ?: safeSpec
        val statsWidth = if (fullscreenSpec != null) width else safeWidth
        val statsHeight = if (fullscreenSpec != null) height else safeHeight
        val statsPlaceable = subcompose(CameraSlot.STATS, compositions.content(
            CameraSlot.STATS, Triple(axis, statsWidth, statsHeight), stats
        ) { stats(axis, statsWidth, statsHeight) })
            .single()
            .measure(if (fullscreenSpec != null) Constraints(0, width, 0, height) else Constraints(0, safeWidth, 0, safeHeight))

        val previewPlaceable = subcompose(CameraSlot.PREVIEW, compositions.content(CameraSlot.PREVIEW, spec, preview) {
            Box(Modifier.fillMaxSize()) { preview(spec) }
        })
            .single()
            .measure(spec.preview.fixedConstraints())
        val controlsPlaceable = subcompose(CameraSlot.SECONDARY_CONTROLS, compositions.content(CameraSlot.SECONDARY_CONTROLS, spec, secondaryControls) {
            Box(Modifier.fillMaxSize()) { secondaryControls(spec) }
        })
            .single()
            .measure(spec.secondaryControls.fixedConstraints())
        val expandedPlaceable = if (showExpandedPanel) subcompose(CameraSlot.EXPANDED_PANEL, compositions.content(CameraSlot.EXPANDED_PANEL, spec, expandedPanel) {
            Box(Modifier.fillMaxSize()) { expandedPanel(spec) }
        })
            .single()
            .measure(spec.expandedPanel.fixedConstraints()) else null
        val primaryPlaceable = subcompose(CameraSlot.PRIMARY_ACTIONS, compositions.content(CameraSlot.PRIMARY_ACTIONS, spec, primaryActions) {
            Box(Modifier.fillMaxSize()) { primaryActions(spec) }
        })
            .single()
            .measure(spec.primaryActions.fixedConstraints())
        val lowLightBoostPlaceable = if (showLowLightBoost) subcompose(CameraSlot.LOW_LIGHT_BOOST_INDICATOR, compositions.content(CameraSlot.LOW_LIGHT_BOOST_INDICATOR, spec, lowLightBoostIndicator) {
            Box(Modifier.fillMaxSize()) { lowLightBoostIndicator(spec) }
        })
            .single()
            .measure(spec.lowLightBoostIndicator.fixedConstraints()) else null
        val manualResetPlaceable = if (showManualReset) subcompose(CameraSlot.MANUAL_RESET, compositions.content(CameraSlot.MANUAL_RESET, spec, manualReset) {
            Box(Modifier.fillMaxSize()) { manualReset(spec) }
        })
            .single()
            .measure(spec.manualReset.fixedConstraints()) else null

        layout(width, height) {
            previewPlaceable.place(spec.preview.left.roundToInt(), spec.preview.top.roundToInt())
            statsPlaceable.place(spec.stats.left.roundToInt(), spec.stats.top.roundToInt())
            controlsPlaceable.place(
                spec.secondaryControls.left.roundToInt(),
                spec.secondaryControls.top.roundToInt()
            )
            expandedPlaceable?.place(spec.expandedPanel.left.roundToInt(), spec.expandedPanel.top.roundToInt())
            primaryPlaceable.place(spec.primaryActions.left.roundToInt(), spec.primaryActions.top.roundToInt())
            lowLightBoostPlaceable?.place(
                spec.lowLightBoostIndicator.left.roundToInt(),
                spec.lowLightBoostIndicator.top.roundToInt()
            )
            manualResetPlaceable?.place(
                spec.manualReset.left.roundToInt(),
                spec.manualReset.top.roundToInt()
            )
        }
    }
}

private fun LayoutRect.fixedConstraints(): Constraints = Constraints.fixed(
    width.roundToInt().coerceAtLeast(0),
    height.roundToInt().coerceAtLeast(0)
)

/** Retains one composition per slot while its immutable geometry and rendering input match. */
private class CameraSlotCompositions {
    private class Entry(val key: Any, val render: Any, val content: @Composable () -> Unit)
    private val entries = mutableMapOf<CameraSlot, Entry>()

    fun content(slot: CameraSlot, key: Any, render: Any, block: @Composable () -> Unit): @Composable () -> Unit {
        val previous = entries[slot]
        if (previous != null && previous.key == key && previous.render === render) return previous.content
        return block.also { entries[slot] = Entry(key, render, it) }
    }
}
