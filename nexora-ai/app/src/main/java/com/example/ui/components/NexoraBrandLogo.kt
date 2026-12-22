package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalNexoraColors

/**
 * Renders the exact official NEXORA AI logo with zero borders, zero background boxes,
 * zero cropping, and strict aspect-ratio preservation (ContentScale.Fit = object-fit: contain).
 */
@Composable
fun NexoraOfficialLogo(
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(id = R.drawable.nexora_official_logo),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(1f),
    )
}

/**
 * Full-screen branded loading state displaying the official NEXORA AI logo
 * with responsive sizing across mobile, tablet, and desktop viewports.
 */
@Composable
fun NexoraLoadingScreen(
    contentDescription: String,
    statusText: String = "",
    modifier: Modifier = Modifier,
) {
    val nexoraColors = LocalNexoraColors.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(nexoraColors.backgroundGradient)
            .safeDrawingPadding()
            .padding(24.dp)
            .testTag("nexora_loading_screen"),
        contentAlignment = Alignment.Center,
    ) {
        val logoSize = when {
            maxWidth >= 900.dp -> 240.dp
            maxWidth >= 600.dp -> 210.dp
            else -> 176.dp
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            NexoraOfficialLogo(
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(logoSize)
                    .testTag("loading_screen_logo"),
            )

            Spacer(modifier = Modifier.height(28.dp))

            LinearProgressIndicator(
                color = nexoraColors.accentCyan,
                trackColor = nexoraColors.cardBorder.copy(alpha = 0.45f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .width(logoSize.coerceAtMost(200.dp))
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )

            if (statusText.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = nexoraColors.subtleText,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
