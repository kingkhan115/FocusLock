package com.focuslock.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.R
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.theme.FocusColors

/**
 * Timer preset chips (15m / 30m / 1h / 2h / 4h / Custom). Uses a wrapping
 * FlowRow so every chip — including Custom — is always visible and easy to
 * tap on any screen width (no hidden horizontal scroll).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerPresetsRow(selectedMs: Long, onSelect: (Long) -> Unit, onCustom: () -> Unit) {
    val presets = listOf(
        "1m" to 60_000L,
        "5m" to 5L * 60_000L,
        "15m" to 15L * 60_000L,
        "30m" to 30L * 60_000L,
        "1h" to 60L * 60_000L
    )
    val customSelected = presets.none { it.second == selectedMs }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        presets.forEach { (label, ms) ->
            PremiumTimerChip(label = label, selected = ms == selectedMs) { onSelect(ms) }
        }
        PremiumTimerChip(
            label = stringResource(R.string.timer_chip_custom),
            selected = customSelected,
            onClick = onCustom
        )
    }
}

@Composable
private fun PremiumTimerChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(90), label = "timerChipScale"
    )
    val shape = RoundedCornerShape(50)
    val bg = if (selected) {
        Brush.horizontalGradient(FocusColors.PrimaryGradient)
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF17253F), Color(0xFF101A2F)))
    }
    Box(
        modifier = Modifier
            .height(40.dp)
            .widthIn(min = 64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (selected) 10.dp else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = FocusColors.Cyan.copy(alpha = 0.50f),
                spotColor = FocusColors.Cyan.copy(alpha = 0.50f)
            )
            .clip(shape)
            .background(bg)
            .border(
                1.dp,
                if (selected) Color.White.copy(alpha = 0.45f)
                else Color.White.copy(alpha = 0.12f),
                shape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else FocusColors.TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Any-duration timer: hours + minutes + seconds fields, live preview and
 * quick duration chips. Minutes may exceed 59 (90 = 1h30m), hours up to 999 —
 * capped only by a 7-day sanity ceiling (same rules as before).
 */
@Composable
fun CustomTimerDialog(onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    var hours by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("30") }
    var seconds by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf<String?>(null) }
    val errPositive = stringResource(R.string.timer_error_positive)
    val errMax = stringResource(R.string.timer_error_max)

    val totalMs = remember(hours, minutes, seconds) {
        val h = (hours.toIntOrNull() ?: 0).coerceIn(0, 999)
        val m = (minutes.toIntOrNull() ?: 0).coerceIn(0, 999)
        val s = (seconds.toIntOrNull() ?: 0).coerceIn(0, 59)
        (h * 3600L + m * 60L + s) * 1000L
    }

    FocusDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.timer_dialog_title),
        accent = FocusColors.Violet,
        accentEnd = FocusColors.Cyan,
        icon = { ClockGlyph(Modifier.size(22.dp), Color.White) },
        confirmText = stringResource(R.string.timer_set),
        onConfirm = {
            when {
                totalMs <= 0L -> error = errPositive
                totalMs > 7L * 24 * 3600 * 1000 -> error = errMax
                else -> onDone(totalMs)
            }
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = onDismiss
    ) {
        // Live preview of the chosen duration
        GlowPanel(accent = FocusColors.Cyan, padding = 14.dp, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    LockdownService.formatDuration(totalMs),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    color = FocusColors.Cyan,
                    maxLines = 1
                )
            }
        }
        // Quick duration chips (language-neutral numeric labels)
        val quick = listOf(
            "1m" to 60_000L,
            "5m" to 5L * 60_000L,
            "15m" to 15L * 60_000L,
            "30m" to 30L * 60_000L,
            "1h" to 60L * 60_000L
        )
        QuickChipRow(
            options = quick,
            onPick = { ms ->
                hours = (ms / 3_600_000L).toString()
                minutes = ((ms % 3_600_000L) / 60_000L).toString()
                seconds = "0"
                error = null
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FocusTextField(
                value = hours,
                onValueChange = { v ->
                    hours = v.filter { it.isDigit() }.take(3)
                    error = null
                },
                label = stringResource(R.string.timer_hours),
                modifier = Modifier.weight(1f),
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.Center
            )
            FocusTextField(
                value = minutes,
                onValueChange = { v ->
                    minutes = v.filter { it.isDigit() }.take(3)
                    error = null
                },
                label = stringResource(R.string.timer_mins),
                modifier = Modifier.weight(1f),
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.Center
            )
            FocusTextField(
                value = seconds,
                onValueChange = { v ->
                    seconds = v.filter { it.isDigit() }.take(2)
                    error = null
                },
                label = stringResource(R.string.timer_seconds),
                modifier = Modifier.weight(1f),
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.Center
            )
        }
        Text(
            stringResource(R.string.timer_dialog_hint),
            style = MaterialTheme.typography.bodySmall,
            color = FocusColors.TextSecondary
        )
        error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = FocusColors.Rose
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickChipRow(options: List<Pair<String, Long>>, onPick: (Long) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { (label, ms) ->
            PremiumPillButton(
                text = label,
                onClick = { onPick(ms) },
                accent = FocusColors.Cyan
            )
        }
    }
}
