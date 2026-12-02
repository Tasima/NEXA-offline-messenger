// HoldToConfirmButton - Danger press-and-hold button with an accessible confirm-dialog fallback.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val HAPTIC_STEPS = 4
private const val HALFWAY = 0.5f

/**
 * Danger button that fires [onConfirmed] after being held for [holdMillis]. A ring fills while
 * held, with haptic ticks at each quarter; releasing early cancels.
 *
 * Accessibility: the semantics click (TalkBack, Switch Access, Voice Access) never needs a
 * hold; it always opens a confirm dialog instead. Progress announces "Keep holding" at 50%
 * and "Confirmed" when done.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 2000,
    confirmBody: String = stringResource(R.string.common_hold_confirm_body),
) {
    val colors = NexaTheme.colors
    val shape = MaterialTheme.shapes.medium
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnConfirmed by rememberUpdatedState(onConfirmed)
    var showDialog by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }
    val halfway = progress.value >= HALFWAY

    LaunchedEffect(progress) {
        snapshotFlow { (progress.value * HAPTIC_STEPS).toInt() }
            .distinctUntilChanged()
            .collect { step ->
                if (step in 1 until HAPTIC_STEPS) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
    }

    val dialogLabel = stringResource(R.string.common_hold_open_dialog)
    val stateText = when {
        confirmed -> stringResource(R.string.common_hold_done)
        halfway -> stringResource(R.string.common_hold_halfway)
        else -> stringResource(R.string.common_hold_hint)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NexaTheme.dimens.buttonHeight)
            .nexaFocusRing(shape)
            .clip(shape)
            .background(colors.error)
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = text
                stateDescription = stateText
                liveRegion = LiveRegionMode.Polite
                onClick(label = dialogLabel) {
                    showDialog = true
                    true
                }
            }
            .pointerInput(holdMillis) {
                detectTapGestures(
                    onPress = {
                        confirmed = false
                        val job: Job = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            confirmed = true
                            currentOnConfirmed()
                            progress.snapTo(0f)
                        }
                        tryAwaitRelease()
                        if (job.isActive) {
                            job.cancel()
                            scope.launch { progress.animateTo(0f, tween(150)) }
                        }
                    },
                )
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        val ringColor = colors.onError
        Canvas(modifier = Modifier.size(20.dp)) {
            val stroke = Stroke(width = 2.dp.toPx())
            drawCircle(color = ringColor.copy(alpha = 0.3f), style = stroke)
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.value,
                useCenter = false,
                style = stroke,
            )
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.onError)
    }

    if (showDialog) {
        NexaConfirmDialog(
            title = text,
            body = confirmBody,
            confirmLabel = text,
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = {
                showDialog = false
                confirmed = true
                currentOnConfirmed()
            },
            onDismiss = { showDialog = false },
            destructive = true,
        )
    }
}

@NexaPreviews
@Composable
private fun HoldToConfirmButtonPreview() {
    NexaPreviewMatrix {
        HoldToConfirmButton(text = "Erase everything", onConfirmed = {})
    }
}
