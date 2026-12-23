package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingWhite
import kotlin.math.max
import kotlin.math.min

/**
 * Nothing OS Split-Fill Node-and-Edge Cumulative Pip Equity Curve (Green above 0, Red below 0).
 */
@Composable
fun PipEquityCurveChart(
    curvePoints: List<Double>,
    modifier: Modifier = Modifier,
    emptyText: String = "CLOSE A POSITION TO PLOT YOUR CUMULATIVE PIP CURVE"
) {
    val shape = remember { RoundedCornerShape(10.dp) }
    if (curvePoints.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(shape)
                .background(NothingBlack)
                .border(1.dp, NothingBorder, shape)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = NothingGrey
            )
        }
        return
    }

    val series = remember(curvePoints) { listOf(0.0) + curvePoints }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f) }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val lineStroke = remember { Stroke(width = 2.0f) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(118.dp)
            .clip(shape)
            .background(NothingBlack)
            .border(1.dp, NothingBorder, shape)
            .padding(10.dp)
    ) {
        val minV = min(0.0, series.minOrNull() ?: 0.0)
        val maxV = max(0.0, series.maxOrNull() ?: 1.0)
        val range = (maxV - minV).coerceAtLeast(1.0)
        val stepX = if (series.size > 1) size.width / (series.size - 1) else size.width

        fun yFor(v: Double): Float = ((maxV - v) / range).toFloat() * size.height
        val zeroY = yFor(0.0).coerceIn(0f, size.height)

        drawLine(NothingBorder, Offset(0f, zeroY), Offset(size.width, zeroY), 1f, pathEffect = dashEffect)

        linePath.reset()
        fillPath.reset()
        for (idx in series.indices) {
            val x = idx * stepX
            val y = yFor(series[idx])
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, zeroY)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, zeroY)
        fillPath.close()

        if (zeroY > 1f) {
            clipRect(left = 0f, top = 0f, right = size.width, bottom = zeroY) {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(NothingGreen.copy(alpha = 0.25f), Color.Transparent), 0f, zeroY)
                )
                drawPath(path = linePath, color = NothingGreen, style = lineStroke)
            }
        }
        if (zeroY < size.height - 1f) {
            clipRect(left = 0f, top = zeroY, right = size.width, bottom = size.height) {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(Color.Transparent, NothingRed.copy(alpha = 0.25f)), zeroY, size.height)
                )
                drawPath(path = linePath, color = NothingRed, style = lineStroke)
            }
        }

        for (idx in 1 until series.size) {
            val x = idx * stepX
            val y = yFor(series[idx])
            val ptCol = if (series[idx] >= series[idx - 1]) NothingGreen else NothingRed
            drawCircle(ptCol, radius = 3.dp.toPx(), center = Offset(x, y))
            drawCircle(NothingWhite, radius = 1.2.dp.toPx(), center = Offset(x, y))
        }
    }
}
