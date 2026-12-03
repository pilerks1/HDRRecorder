package com.pilerks1.hdrrecorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles

/** Labeled dropdown row shared by settings and the compatibility report. */
@Composable
fun <T> ChoiceRow(
    label: String,
    value: String,
    choices: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    isCompatible: (T) -> Boolean = { true },
    enabled: Boolean = true
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.rowGap),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = UiTextStyles.Settings.rowTitleSize,
            color = if (enabled) Color.White else Color.Gray)
        ChoiceDropdown(value, choices, onSelect, enabled = enabled, isCompatible = isCompatible)
    }
}

@Composable
fun <T> ChoiceDropdown(
    value: String,
    choices: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isCompatible: (T) -> Boolean = { true }
) {
    val available = enabled && choices.isNotEmpty()
    var expanded by remember(available, choices) { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val scrollbarColor = MaterialTheme.colorScheme.onSurface
    val wraps = value.contains(' ')
    Box(modifier) {
        Button(
            onClick = { expanded = true },
            enabled = available,
            modifier = if (wraps) Modifier.widthIn(max = SettingsDimensions.dropdownMaxWidth + SettingsDimensions.dropdownExtraWidth) else Modifier,
            contentPadding = PaddingValues(horizontal = SettingsDimensions.dropdownHorizontalPadding, vertical = SettingsDimensions.dropdownVerticalPadding),
            colors = surfaceButtonColors().copy(
                disabledContainerColor = Color.DarkGray,
                disabledContentColor = Color.Gray
            )
        ) {
            Text(value, modifier = if (wraps) Modifier.widthIn(max = SettingsDimensions.dropdownMaxWidth) else Modifier,
                fontSize = UiTextStyles.Settings.choiceLabelSize, lineHeight = UiTextStyles.Settings.choiceLineHeight, textAlign = TextAlign.Center,
                softWrap = wraps, overflow = TextOverflow.Clip)
        }
        DropdownMenu(
            expanded = expanded && available,
            onDismissRequest = { expanded = false },
            scrollState = scrollState,
            modifier = Modifier.heightIn(max = SettingsDimensions.dropdownMaxHeight).drawWithContent {
                drawContent()
                if (scrollState.maxValue > 0) {
                    val inset = SettingsDimensions.scrollbarInset.toPx()
                    val trackHeight = (size.height - 2 * inset).coerceAtLeast(0f)
                    val viewportHeight = scrollState.viewportSize.toFloat()
                    val thumbHeight = (trackHeight * viewportHeight / (viewportHeight + scrollState.maxValue))
                        .coerceIn(SettingsDimensions.scrollbarMinThumbHeight.toPx().coerceAtMost(trackHeight), trackHeight)
                    val thumbTop = inset + (trackHeight - thumbHeight) * scrollState.value / scrollState.maxValue
                    val width = SettingsDimensions.scrollbarWidth.toPx()
                    val left = size.width - SettingsDimensions.scrollbarEdgeGap.toPx() - width
                    drawRoundRect(scrollbarColor.copy(alpha = 0.15f), Offset(left, inset),
                        Size(width, trackHeight), CornerRadius(width))
                    drawRoundRect(scrollbarColor.copy(alpha = 0.65f), Offset(left, thumbTop),
                        Size(width, thumbHeight), CornerRadius(width))
                }
            }
        ) {
            choices.forEach { (choice, name) ->
                val nameWraps = name.contains(' ')
                DropdownMenuItem(
                    text = {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(name, modifier = if (nameWraps) Modifier.widthIn(max = SettingsDimensions.dropdownMaxWidth) else Modifier,
                                color = if (isCompatible(choice)) LocalContentColor.current else Color.Gray,
                                textAlign = TextAlign.Center, lineHeight = UiTextStyles.Settings.menuLineHeight,
                                softWrap = nameWraps, overflow = TextOverflow.Clip)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = SettingsDimensions.dropdownHorizontalPadding),
                    onClick = {
                        expanded = false
                        onSelect(choice)
                    }
                )
            }
        }
    }
}

/** Neutral surface buttons shared by the settings and compatibility screens. */
@Composable
internal fun surfaceButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
)
