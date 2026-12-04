package com.pilerks1.hdrrecorder.ui.style

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Camera overlay text that Material's type scale does not cover; sizes are fixed for measured layouts and emphasis uses Material's Medium weight. */
internal object UiTextStyles {
    object Slider {
        val liveReadout = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
        val tick = TextStyle(fontSize = 10.sp)
        val rangeTick = TextStyle(fontSize = 10.sp)
        val rangeThumb = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    object Stats {
        val normal = StatsTypography(12.sp)
        val compact = StatsTypography(10.sp)
    }
}

/** One source of text styles for both stats measurement and rendering. */
internal data class StatsTypography(val fontSize: TextUnit) {
    private fun style(weight: FontWeight) =
        TextStyle(fontSize = fontSize, letterSpacing = 0.sp, fontWeight = weight)

    val headerStyle = style(FontWeight.Medium)
    val labelStyle = style(FontWeight.Medium)
    val valueStyle = style(FontWeight.Normal)
}
