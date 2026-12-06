package com.vpnclient.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.vpnclient.app.R
import com.vpnclient.app.ui.theme.AccentAmber
import com.vpnclient.app.ui.theme.AccentGreen
import com.vpnclient.app.ui.theme.RingCoral
import com.vpnclient.app.ui.theme.RingPurple
import com.vpnclient.app.vpn.service.VpnState

@Composable
fun PulsingConnectButton(
    vpnState: VpnState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val isConnected = vpnState is VpnState.Connected
    val isConnecting = vpnState is VpnState.Connecting

    Box(
        modifier = modifier.size(184.dp),
        contentAlignment = Alignment.Center
    ) {
        // 1. Strong, clearly visible Neon Corona Glow behind the circular logo
        val glowColors = when {
            isConnected -> listOf(
                AccentGreen.copy(alpha = 0.85f),
                AccentGreen.copy(alpha = 0.40f),
                Color.Transparent
            )
            isConnecting -> listOf(
                RingCoral.copy(alpha = 0.70f),
                AccentAmber.copy(alpha = 0.30f),
                Color.Transparent
            )
            else -> listOf(
                RingPurple.copy(alpha = 0.50f),
                RingCoral.copy(alpha = 0.22f),
                Color.Transparent
            )
        }

        Canvas(
            modifier = Modifier
                .size(180.dp)
                .scale(if (isConnected || isConnecting) pulseScale else 1f)
        ) {
            drawCircle(
                brush = Brush.radialGradient(colors = glowColors)
            )
        }

        // 2. Hidden, Orbiting "Eclipse-like" Edge Glow During Connection
        // Completely obscured behind the circular logo (Moon blocking the Sun),
        // only the concentrated flare & trailing soft glow bleed out from the rim.
        if (isConnecting) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .rotate(orbitAngle)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.65f to Color.Transparent,
                            0.82f to RingCoral.copy(alpha = 0.45f),
                            0.91f to AccentAmber.copy(alpha = 0.95f),
                            0.95f to Color.White.copy(alpha = 0.95f),
                            0.98f to RingCoral.copy(alpha = 0.65f),
                            1.00f to Color.Transparent
                        )
                    )
            )
        }

        // 3. Clean Circular App Logo directly on transparent background (no square container)
        Image(
            painter = painterResource(id = R.drawable.ic_vline_logo),
            contentDescription = "اتصال",
            modifier = Modifier
                .size(122.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        )
    }
}
