package com.tradelogfa.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The reading direction determines where the earlier and later dates sit. */
@Composable
internal fun PeriodStepper(
    previousLabel: String,
    nextLabel: String,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    content: @Composable BoxScope.() -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(previousLabel, rtl, onPrevious)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center, content = content)
        StepButton(nextLabel, !rtl, onNext)
    }
}

@Composable
private fun StepButton(label: String, pointsRight: Boolean, onClick: (() -> Unit)?) {
    FilledTonalIconButton(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        shape = MaterialTheme.shapes.small,
    ) {
        val color = LocalContentColor.current
        Canvas(Modifier.size(20.dp)) {
            val inside = size.width * if (pointsRight) 0.38f else 0.62f
            val outside = size.width - inside
            val chevron = Path().apply {
                moveTo(inside, size.height * 0.25f)
                lineTo(outside, size.height * 0.5f)
                lineTo(inside, size.height * 0.75f)
            }
            drawPath(chevron, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
