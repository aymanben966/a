package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BarBucket
import com.example.domain.DhikrBreakdownItem
import com.example.ui.theme.ChartAmber
import com.example.ui.theme.ChartSage
import com.example.ui.theme.ChartSlate
import com.example.ui.theme.ChartTeal
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.GoldWarm

@Composable
fun InteractiveBarChart(
    buckets: List<BarBucket>,
    selectedIndex: Int?,
    onSelectBar: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxVal = (buckets.maxOfOrNull { it.value } ?: 0).coerceAtLeast(1)
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val voiceColor = MaterialTheme.colorScheme.primary
    val manualColor = MaterialTheme.colorScheme.secondary

    Column(modifier = modifier.fillMaxWidth()) {
        // Legend + Selected detail chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(color = voiceColor, label = "صوتي")
                LegendDot(color = manualColor, label = "يدوي")
            }

            AnimatedVisibility(visible = selectedIndex != null && selectedIndex in buckets.indices) {
                val selected = selectedIndex?.let { buckets.getOrNull(it) }
                if (selected != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = "${selected.label}: ${selected.value} (${selected.voiceCount} صوتي / ${selected.manualCount} يدوي)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            buckets.forEachIndexed { index, bucket ->
                val isSelected = selectedIndex == index
                val totalFrac by animateFloatAsState(
                    targetValue = if (bucket.value == 0) 0f else (bucket.value.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f),
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "bar_$index",
                )
                val voiceFrac = if (bucket.value > 0) bucket.voiceCount.toFloat() / bucket.value.toFloat() else 0f

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectBar(index) }
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        text = if (bucket.value > 0) bucket.value.toString() else "",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected || bucket.isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected || bucket.isCurrent) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    Box(
                        modifier = Modifier
                            .width(if (buckets.size <= 6) 24.dp else 18.dp)
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(trackColor),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (totalFrac > 0f) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(totalFrac)
                                    .clip(RoundedCornerShape(8.dp)),
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                // Manual part on top (warm gold)
                                val manualFrac = (1f - voiceFrac).coerceIn(0f, 1f)
                                if (manualFrac > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(manualFrac)
                                            .background(manualColor.copy(alpha = if (isSelected) 1f else 0.88f))
                                    )
                                }
                                // Voice part on bottom (deep emerald)
                                if (voiceFrac > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(voiceFrac)
                                            .background(voiceColor.copy(alpha = if (isSelected) 1f else 0.92f))
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (bucket.isCurrent || isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (bucket.isCurrent || isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceVsManualRibbon(
    voiceCount: Int,
    manualCount: Int,
    modifier: Modifier = Modifier,
) {
    val total = (voiceCount + manualCount).coerceAtLeast(1)
    val voiceRatio by animateFloatAsState(
        targetValue = if (voiceCount + manualCount == 0) 0.5f else voiceCount.toFloat() / total.toFloat(),
        animationSpec = tween(420),
        label = "voice_ratio",
    )
    val voicePct = if (voiceCount + manualCount == 0) 0 else ((voiceCount * 100f) / total).toInt()
    val manualPct = if (voiceCount + manualCount == 0) 0 else (100 - voicePct)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "صوتي: $voiceCount ($voicePct%)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "يدوي: $manualCount ($manualPct%)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.outlineVariant),
        ) {
            if (voiceCount + manualCount > 0) {
                if (voiceRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(voiceRatio.coerceAtLeast(0.01f))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                val manualWeight = (1f - voiceRatio)
                if (manualWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(manualWeight.coerceAtLeast(0.01f))
                            .background(MaterialTheme.colorScheme.secondary)
                    )
                }
            }
        }
    }
}

@Composable
fun DhikrDonutChart(
    breakdown: List<DhikrBreakdownItem>,
    totalCount: Int,
    modifier: Modifier = Modifier,
) {
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        ChartTeal,
        ChartSage,
        ChartAmber,
        ChartSlate,
    )
    val displayItems = breakdown.take(5)
    val othersCount = breakdown.drop(5).sumOf { it.count }
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            modifier = Modifier.size(134.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 20.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke),
                )

                if (totalCount > 0) {
                    var startAngle = -90f
                    displayItems.forEachIndexed { idx, item ->
                        val sweep = (item.count.toFloat() / totalCount.toFloat()) * 360f
                        drawArc(
                            color = palette[idx % palette.size],
                            startAngle = startAngle,
                            sweepAngle = (sweep - 2f).coerceAtLeast(1.5f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt),
                        )
                        startAngle += sweep
                    }
                    if (othersCount > 0) {
                        val sweep = (othersCount.toFloat() / totalCount.toFloat()) * 360f
                        drawArc(
                            color = palette.last(),
                            startAngle = startAngle,
                            sweepAngle = (sweep - 2f).coerceAtLeast(1.5f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt),
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = totalCount.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                Text(
                    text = "تسبيحة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            displayItems.forEachIndexed { idx, item ->
                val pct = (item.shareFraction * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(palette[idx % palette.size])
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (othersCount > 0) {
                val pct = ((othersCount.toFloat() / totalCount.coerceAtLeast(1)) * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(palette.last())
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "أذكار أخرى",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
