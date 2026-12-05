package com.locai.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.locai.app.data.model.CompatibilityStatus
import com.locai.app.ui.theme.LocAiAmber
import com.locai.app.ui.theme.LocAiEmerald
import com.locai.app.ui.theme.LocAiRed

@Composable
fun CompatibilityBadge(
    status: CompatibilityStatus,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon, text) = when (status) {
        CompatibilityStatus.RECOMMENDED -> Quad(
            LocAiEmerald.copy(alpha = 0.16f),
            LocAiEmerald,
            Icons.Outlined.CheckCircle,
            if (compact) "Recommended" else "Recommended for Device"
        )
        CompatibilityStatus.COMPATIBLE_TIGHT -> Quad(
            LocAiAmber.copy(alpha = 0.18f),
            LocAiAmber,
            Icons.Outlined.WarningAmber,
            if (compact) "Tight Fit" else "Compatible (Tight Fit)"
        )
        CompatibilityStatus.NOT_COMPATIBLE -> Quad(
            LocAiRed.copy(alpha = 0.16f),
            LocAiRed,
            Icons.Outlined.Block,
            if (compact) "Incompatible" else "Not Compatible"
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg
        )
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
