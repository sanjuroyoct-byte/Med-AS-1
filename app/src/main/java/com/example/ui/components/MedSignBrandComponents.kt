package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DeepNavy20
import com.example.ui.theme.LocalMedAsColors
import com.example.ui.theme.MedicalTeal80

/**
 * Official MED SIGN brand constants shared across UI headers, footers,
 * About cards, PDF exports, and notifications.
 */
object MedSignBrand {
    const val OFFICIAL_NAME = "MED SIGN"
    const val TAGLINE = "MBBS Academic Learning, Testing & Exam Platform"
    const val SHORT_TAGLINE = "Medical Academic Excellence"
    const val FOOTER_NOTE = "MED SIGN · Medical Academic Platform"
}

/**
 * Refined MED SIGN vector emblem framed inside a deep academic navy & medical teal badge.
 */
@Composable
fun MedSignLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    containerColor: Color = DeepNavy20,
    borderColor: Color = MedicalTeal80.copy(alpha = 0.45f)
) {
    Surface(
        modifier = modifier.size(size),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(id = R.drawable.ic_med_sign_logo),
                contentDescription = "${MedSignBrand.OFFICIAL_NAME} Emblem",
                modifier = Modifier.size(size * 0.72f)
            )
        }
    }
}

/**
 * Horizontal MED SIGN wordmark + emblem lockup for Splash, Auth, Welcome,
 * navigation headers, and About cards.
 */
@Composable
fun MedSignBrandLockup(
    modifier: Modifier = Modifier,
    subtitle: String? = MedSignBrand.SHORT_TAGLINE,
    onDarkSurface: Boolean = false,
    logoSize: Dp = 44.dp
) {
    val ext = LocalMedAsColors.current
    val titleColor = if (onDarkSurface) ext.heroOnPrimary else MaterialTheme.colorScheme.primary
    val subtitleColor = if (onDarkSurface) ext.heroMutedInk else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MedSignLogoMark(
            size = logoSize,
            containerColor = if (onDarkSurface) ext.heroPillSurface else DeepNavy20,
            borderColor = MedicalTeal80.copy(alpha = if (onDarkSurface) 0.45f else 0.35f)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = MedSignBrand.OFFICIAL_NAME,
                style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 0.6.sp),
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Quiet official MED SIGN footer attribution for dashboards and institutional portals.
 */
@Composable
fun MedSignFooterBar(
    modifier: Modifier = Modifier,
    detail: String = MedSignBrand.FOOTER_NOTE
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
