package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ListenMode
import com.example.domain.MicStatus
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun MicStatusBadge(
    micStatus: MicStatus,
    listenMode: ListenMode,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulse_alpha",
    )

    val (label, dotColor, bgColor) = when (micStatus) {
        MicStatus.Listening -> Triple(
            stringResource(R.string.mic_status_listening),
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        )
        MicStatus.Processing -> Triple(
            stringResource(R.string.mic_status_processing),
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
        )
        MicStatus.Unavailable -> Triple(
            stringResource(R.string.mic_status_unavailable),
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        )
        is MicStatus.Error -> Triple(
            micStatus.message,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        )
        MicStatus.Stopped -> Triple(
            if (listenMode == ListenMode.HOLD) stringResource(R.string.mic_status_hold_prompt)
            else stringResource(R.string.mic_status_stopped),
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            MaterialTheme.colorScheme.surfaceVariant,
        )
    }

    val isAnimated = micStatus == MicStatus.Listening || micStatus == MicStatus.Processing

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = if (isAnimated) pulseAlpha else 1f))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun LiveWaveformVisualizer(
    rmsLevel: Float,
    isListening: Boolean,
    isProcessing: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "wave_phase")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
    val smoothRms by animateFloatAsState(
        targetValue = when {
            isListening -> rmsLevel.coerceIn(0.18f, 1f)
            isProcessing -> 0.45f
            else -> 0.08f
        },
        animationSpec = tween(140),
        label = "smooth_rms",
    )

    val activeColor = if (isProcessing) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val idleColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 24.dp),
    ) {
        val barCount = 31
        val gap = size.width / barCount
        val barWidth = (gap * 0.46f).coerceIn(3f, 8f)
        val centerY = size.height / 2f
        val mid = (barCount - 1) / 2f

        for (i in 0 until barCount) {
            val distanceFromCenter = abs(i - mid) / mid
            val envelope = (1f - distanceFromCenter * 0.78f).coerceIn(0.18f, 1f)
            val ripple = if (isListening || isProcessing) {
                (0.55f + 0.45f * sin(phase + i * 0.55f)).coerceIn(0.2f, 1f)
            } else {
                0.35f + 0.25f * sin(i * 0.9f)
            }
            val barHeight = (size.height * 0.92f * envelope * smoothRms * ripple)
                .coerceAtLeast(6f)
            val x = i * gap + (gap - barWidth) / 2f
            val color = if (isListening || isProcessing) {
                activeColor.copy(alpha = (0.35f + 0.65f * envelope))
            } else {
                idleColor
            }

            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun CircularTasbihRing(
    count: Int,
    targetCount: Int,
    vocalizedTitle: String,
    pulseSeq: Long,
    pulseDelta: Int,
    onTargetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeTarget = targetCount.coerceAtLeast(1)
    val rawProgress = (count.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
    val percent = ((count.toFloat() / safeTarget.toFloat()) * 100f).toInt().coerceAtMost(999)

    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "ring_progress",
    )

    val scaleAnim = remember { Animatable(1f) }
    var showDeltaBadge by remember { mutableStateOf(false) }

    LaunchedEffect(pulseSeq) {
        if (pulseSeq > 0L) {
            showDeltaBadge = true
            scaleAnim.snapTo(1.06f)
            scaleAnim.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 450f))
            delay(550L)
            showDeltaBadge = false
        }
    }

    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val goldColor = MaterialTheme.colorScheme.secondary
    val ringColor = if (count >= safeTarget) goldColor else primaryColor

    Box(
        modifier = modifier
            .size(258.dp)
            .scale(scaleAnim.value),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 14.dp.toPx()
            val inset = strokeWidth / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer subtle halo
            drawCircle(
                color = ringColor.copy(alpha = 0.05f),
                radius = size.minDimension / 2f,
            )
            // Track circle
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            // Progress arc
            if (animatedProgress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(primaryColor, ringColor, primaryColor)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 30.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedVisibility(
                visible = showDeltaBadge,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(240)),
            ) {
                Text(
                    text = "+$pulseDelta",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = ringColor,
                    ),
                )
            }
            if (!showDeltaBadge) {
                Spacer(modifier = Modifier.height(22.dp))
            }

            Text(
                text = count.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                ),
            )

            Text(
                text = vocalizedTitle,
                style = MaterialTheme.typography.headlineMedium.copy(
                    color = MaterialTheme.colorScheme.primary,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onTargetClick)
                    .testTag("goal_pill_button"),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = "الهدف $safeTarget ($percent%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
fun EmeraldMicButton(
    micStatus: MicStatus,
    listenMode: ListenMode,
    isAvailable: Boolean,
    onTapToggle: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnTapToggle by androidx.compose.runtime.rememberUpdatedState(onTapToggle)
    val currentOnHoldStart by androidx.compose.runtime.rememberUpdatedState(onHoldStart)
    val currentOnHoldEnd by androidx.compose.runtime.rememberUpdatedState(onHoldEnd)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    val isActive = micStatus == MicStatus.Listening || micStatus == MicStatus.Processing
    val isError = micStatus is MicStatus.Error
    val infinite = rememberInfiniteTransition(label = "mic_breath")
    val ringScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ring_scale",
    )

    val primary = MaterialTheme.colorScheme.primary
    val containerColor = when {
        !isAvailable -> MaterialTheme.colorScheme.surfaceVariant
        isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
        isActive -> primary
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val iconColor = when {
        !isAvailable -> MaterialTheme.colorScheme.onSurfaceVariant
        isError -> MaterialTheme.colorScheme.error
        isActive -> MaterialTheme.colorScheme.onPrimary
        else -> primary
    }

    Box(
        modifier = modifier.size(104.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(ringScale)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.20f))
            )
        }

        val buttonModifier = if (listenMode == ListenMode.HOLD && isAvailable) {
            Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(containerColor)
                .testTag("mic_primary_button")
                .pointerInput(listenMode, isAvailable) {
                    detectTapGestures(
                        onPress = {
                            haptics.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                            )
                            currentOnHoldStart()
                            try {
                                tryAwaitRelease()
                            } finally {
                                currentOnHoldEnd()
                            }
                        }
                    )
                }
        } else {
            Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(containerColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = true),
                    onClick = {
                        haptics.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                        )
                        currentOnTapToggle()
                    },
                )
                .testTag("mic_primary_button")
        }

        Box(
            modifier = buttonModifier,
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = when {
                    !isAvailable -> Icons.Rounded.MicOff
                    micStatus == MicStatus.Processing -> Icons.Rounded.GraphicEq
                    else -> Icons.Rounded.Mic
                },
                contentDescription = stringResource(R.string.cd_mic_button),
                tint = iconColor,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}
