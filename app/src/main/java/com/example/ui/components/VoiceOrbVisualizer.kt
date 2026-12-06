package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LiveSessionStatus
import com.example.model.Speaker
import com.example.model.TranscriptEntry
import com.example.model.VoiceInterfaceMode
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SolarAmber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VoiceOrbVisualizer(
    status: LiveSessionStatus,
    isWaveActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interfaceMode: VoiceInterfaceMode = VoiceInterfaceMode.ORB,
    orbSize: Dp = 212.dp,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val surfaceColor = MaterialTheme.colorScheme.surface

    val activeColor = when (status) {
        LiveSessionStatus.LISTENING -> if (isWaveActive) tertiaryColor else primaryColor
        LiveSessionStatus.CONNECTING -> secondaryColor
        LiveSessionStatus.MUTED -> MaterialTheme.colorScheme.onSurfaceVariant
        LiveSessionStatus.ERROR -> errorColor
        LiveSessionStatus.IDLE -> when (interfaceMode) {
            VoiceInterfaceMode.FEMALE_FACE -> NeonMagenta
            VoiceInterfaceMode.CONSCIOUSNESS -> SolarAmber
            else -> primaryColor
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "cyber_orb_transition")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    LiveSessionStatus.CONNECTING -> 1400
                    LiveSessionStatus.LISTENING -> 2200
                    else -> 5200
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_phase",
    )

    val breath by infiniteTransition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_breath",
    )

    val pulseRing by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_shockwave",
    )

    val energyScale by animateFloatAsState(
        targetValue = when (status) {
            LiveSessionStatus.LISTENING -> if (isWaveActive) 1.07f else 1.01f
            LiveSessionStatus.CONNECTING -> 0.99f
            LiveSessionStatus.MUTED -> 0.90f
            LiveSessionStatus.ERROR -> 0.94f
            LiveSessionStatus.IDLE -> 0.96f
        },
        animationSpec = spring(),
        label = "orb_energy",
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(orbSize)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, color = activeColor),
                onClick = onClick,
            )
            .testTag("live_orb_button"),
    ) {
        when (interfaceMode) {
            VoiceInterfaceMode.MALE_FACE -> {
                MaleJarvisFaceCanvas(
                    status = status,
                    isWaveActive = isWaveActive,
                    phase = phase,
                    breath = breath,
                    activeColor = activeColor,
                    modifier = Modifier.size(orbSize),
                )
            }

            VoiceInterfaceMode.FEMALE_FACE -> {
                FemaleCompanionFaceCanvas(
                    status = status,
                    isWaveActive = isWaveActive,
                    phase = phase,
                    breath = breath,
                    activeColor = if (status == LiveSessionStatus.LISTENING) NeonMagenta else activeColor,
                    modifier = Modifier.size(orbSize),
                )
            }

            else -> {
                Canvas(modifier = Modifier.size(orbSize)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f
                    val coreRadius = maxRadius * 0.50f * energyScale * breath

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeColor.copy(alpha = if (status == LiveSessionStatus.LISTENING) 0.40f else 0.22f),
                                secondaryColor.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = maxRadius,
                        ),
                        radius = maxRadius,
                        center = center,
                    )

                    if (status == LiveSessionStatus.LISTENING || status == LiveSessionStatus.CONNECTING) {
                        val shockRadius = coreRadius + (maxRadius - coreRadius) * pulseRing
                        drawCircle(
                            color = activeColor.copy(alpha = (1f - pulseRing) * 0.45f),
                            radius = shockRadius,
                            center = center,
                            style = Stroke(width = 2.5f),
                        )
                    }

                    val ringRadius = maxRadius * 0.72f * energyScale
                    val barCount = 48
                    for (i in 0 until barCount) {
                        val angle = (i.toFloat() / barCount) * (2f * PI).toFloat() + phase * 0.35f
                        val waveAmp = when (status) {
                            LiveSessionStatus.LISTENING -> if (isWaveActive) 18f else 9f
                            LiveSessionStatus.CONNECTING -> 11f
                            else -> 4f
                        }
                        val harmonic = (sin(angle * 5f + phase * 2.4f) * 0.65f +
                            cos(angle * 3f - phase * 1.5f) * 0.35f) * waveAmp
                        val rStart = ringRadius - 3f
                        val rEnd = ringRadius + harmonic.coerceAtLeast(3.5f)
                        drawLine(
                            color = when (i % 3) {
                                0 -> activeColor.copy(alpha = 0.85f)
                                1 -> NeonViolet.copy(alpha = 0.70f)
                                else -> secondaryColor.copy(alpha = 0.72f)
                            },
                            start = Offset(center.x + cos(angle) * rStart, center.y + sin(angle) * rStart),
                            end = Offset(center.x + cos(angle) * rEnd, center.y + sin(angle) * rEnd),
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round,
                        )
                    }

                    val outerArcSize = Size(maxRadius * 1.66f, maxRadius * 1.66f)
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color.Transparent, activeColor, NeonViolet, Color.Transparent),
                            center = center,
                        ),
                        startAngle = Math.toDegrees(phase.toDouble()).toFloat(),
                        sweepAngle = if (status == LiveSessionStatus.CONNECTING) 210f else 135f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerArcSize.width / 2f, center.y - outerArcSize.height / 2f),
                        size = outerArcSize,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round),
                    )

                    val innerArcSize = Size(maxRadius * 1.28f, maxRadius * 1.28f)
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color.Transparent, secondaryColor, activeColor, Color.Transparent),
                            center = center,
                        ),
                        startAngle = -Math.toDegrees(phase.toDouble()).toFloat() * 1.3f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(center.x - innerArcSize.width / 2f, center.y - innerArcSize.height / 2f),
                        size = innerArcSize,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round),
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.90f),
                                activeColor.copy(alpha = 0.92f),
                                NeonViolet.copy(alpha = 0.85f),
                                secondaryColor.copy(alpha = 0.75f),
                                surfaceColor,
                            ),
                            center = Offset(center.x - coreRadius * 0.25f, center.y - coreRadius * 0.25f),
                            radius = coreRadius * 1.45f,
                        ),
                        radius = coreRadius,
                        center = center,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(surfaceColor.copy(alpha = 0.36f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                ) {
                    val icon = when (status) {
                        LiveSessionStatus.LISTENING, LiveSessionStatus.CONNECTING -> Icons.Rounded.GraphicEq
                        LiveSessionStatus.MUTED -> Icons.Rounded.MicOff
                        LiveSessionStatus.ERROR -> Icons.Rounded.Refresh
                        LiveSessionStatus.IDLE -> Icons.Rounded.Mic
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Voice orb control",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MaleJarvisFaceCanvas(
    status: LiveSessionStatus,
    isWaveActive: Boolean,
    phase: Float,
    breath: Float,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f

        // Outer holographic HUD glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NeonCyan.copy(alpha = 0.30f),
                    Color(0xFF0A2444).copy(alpha = 0.22f),
                    Color.Transparent,
                ),
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        // Rotating tactical HUD ring
        val hudSize = Size(r * 1.78f, r * 1.78f)
        drawArc(
            color = NeonCyan.copy(alpha = 0.75f),
            startAngle = Math.toDegrees(phase.toDouble()).toFloat(),
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(c.x - hudSize.width / 2f, c.y - hudSize.height / 2f),
            size = hudSize,
            style = Stroke(width = 4f, cap = StrokeCap.Round),
        )
        drawArc(
            color = NeonMint.copy(alpha = 0.55f),
            startAngle = Math.toDegrees(phase.toDouble()).toFloat() + 180f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(c.x - hudSize.width / 2f, c.y - hudSize.height / 2f),
            size = hudSize,
            style = Stroke(width = 4f, cap = StrokeCap.Round),
        )

        // Angular JARVIS cyber helmet silhouette
        val facePath = Path().apply {
            moveTo(c.x, c.y - r * 0.62f * breath)
            lineTo(c.x + r * 0.44f, c.y - r * 0.34f)
            lineTo(c.x + r * 0.38f, c.y + r * 0.28f)
            lineTo(c.x + r * 0.16f, c.y + r * 0.58f)
            lineTo(c.x - r * 0.16f, c.y + r * 0.58f)
            lineTo(c.x - r * 0.38f, c.y + r * 0.28f)
            lineTo(c.x - r * 0.44f, c.y - r * 0.34f)
            close()
        }
        drawPath(
            path = facePath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0D213B), Color(0xFF071122))
            ),
        )
        drawPath(
            path = facePath,
            color = activeColor.copy(alpha = 0.85f),
            style = Stroke(width = 3.5f),
        )

        // Glowing tactical visor eyes
        val eyeY = c.y - r * 0.10f
        val eyeW = r * 0.22f
        val eyeH = r * 0.085f
        val eyeGlow = if (status == LiveSessionStatus.MUTED) Color.Gray else NeonCyan
        drawRoundRect(
            color = eyeGlow,
            topLeft = Offset(c.x - r * 0.28f, eyeY),
            size = Size(eyeW, eyeH),
            cornerRadius = CornerRadius(8f, 8f),
        )
        drawRoundRect(
            color = eyeGlow,
            topLeft = Offset(c.x + r * 0.06f, eyeY),
            size = Size(eyeW, eyeH),
            cornerRadius = CornerRadius(8f, 8f),
        )

        // Voice-reactive mouth spectrum bars
        val mouthY = c.y + r * 0.28f
        val barCount = 9
        val spacing = r * 0.065f
        val startX = c.x - ((barCount - 1) * spacing) / 2f
        for (i in 0 until barCount) {
            val centerFactor = 1f - abs(i - 4) * 0.16f
            val amp = when {
                status == LiveSessionStatus.LISTENING && isWaveActive ->
                    (sin(phase * 3f + i * 0.8f) * 0.5f + 0.5f) * r * 0.16f * centerFactor + 4f
                status == LiveSessionStatus.LISTENING || status == LiveSessionStatus.CONNECTING ->
                    (sin(phase * 2f + i * 0.6f) * 0.5f + 0.5f) * r * 0.08f * centerFactor + 3f
                else -> 3.5f
            }
            val x = startX + i * spacing
            drawLine(
                color = activeColor,
                start = Offset(x, mouthY - amp),
                end = Offset(x, mouthY + amp),
                strokeWidth = 4.5f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun FemaleCompanionFaceCanvas(
    status: LiveSessionStatus,
    isWaveActive: Boolean,
    phase: Float,
    breath: Float,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f

        // Luminous rose-violet aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NeonMagenta.copy(alpha = 0.34f),
                    NeonViolet.copy(alpha = 0.18f),
                    Color.Transparent,
                ),
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        // Flowing luminous halo ring
        val haloSize = Size(r * 1.70f, r * 1.70f)
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(Color.Transparent, NeonMagenta, NeonCyan, NeonViolet, Color.Transparent),
                center = c,
            ),
            startAngle = -Math.toDegrees(phase.toDouble()).toFloat(),
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(c.x - haloSize.width / 2f, c.y - haloSize.height / 2f),
            size = haloSize,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round),
        )

        // Sculpted oval holographic face
        val ovalW = r * 0.88f * breath
        val ovalH = r * 1.12f * breath
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF2B123A), Color(0xFF140A24))
            ),
            topLeft = Offset(c.x - ovalW / 2f, c.y - ovalH / 2f),
            size = Size(ovalW, ovalH),
        )
        drawOval(
            brush = Brush.linearGradient(colors = listOf(NeonMagenta, NeonCyan)),
            topLeft = Offset(c.x - ovalW / 2f, c.y - ovalH / 2f),
            size = Size(ovalW, ovalH),
            style = Stroke(width = 3.5f),
        )

        // Expressive glowing eyes with gentle pulse
        val eyeY = c.y - r * 0.10f
        val eyeRadius = r * 0.075f
        val eyeTint = if (status == LiveSessionStatus.MUTED) Color.Gray else Color(0xFFFFA8D8)
        drawCircle(color = eyeTint, radius = eyeRadius, center = Offset(c.x - r * 0.17f, eyeY))
        drawCircle(color = eyeTint, radius = eyeRadius, center = Offset(c.x + r * 0.17f, eyeY))
        drawCircle(color = Color.White, radius = eyeRadius * 0.36f, center = Offset(c.x - r * 0.15f, eyeY - 3f))
        drawCircle(color = Color.White, radius = eyeRadius * 0.36f, center = Offset(c.x + r * 0.19f, eyeY - 3f))

        // Reactive voice smile wave
        val mouthY = c.y + r * 0.24f
        val waveAmp = if (status == LiveSessionStatus.LISTENING && isWaveActive) {
            (sin(phase * 3.5f) * 0.5f + 0.5f) * r * 0.11f + 4f
        } else {
            5f
        }
        val smilePath = Path().apply {
            moveTo(c.x - r * 0.18f, mouthY)
            quadraticTo(c.x, mouthY + waveAmp * 1.5f, c.x + r * 0.18f, mouthY)
        }
        drawPath(
            path = smilePath,
            color = activeColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun ConsciousnessModeOverlay(
    status: LiveSessionStatus,
    statusText: String,
    activeModelName: String?,
    personaTitle: String,
    voiceName: String,
    transcripts: List<TranscriptEntry>,
    onOrbClick: () -> Unit,
    onToggleMute: () -> Unit,
    onReconnect: () -> Unit,
    onStopLive: () -> Unit,
    onExit: () -> Unit,
) {
    var showTranscripts by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "consciousness_core")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "c_phase",
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "c_pulse",
    )

    val goldCore = Color(0xFFFFC107)
    val deepAmber = Color(0xFFFF6F00)
    val paleGold = Color(0xFFFFECB3)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1E1404), Color(0xFF070503), Color.Black)
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onExit,
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF241A08),
                    border = BorderStroke(1.dp, goldCore.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "Main UI",
                            tint = goldCore,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Main UI",
                            style = MaterialTheme.typography.labelMedium,
                            color = paleGold,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "CONSCIOUSNESS",
                        style = MaterialTheme.typography.labelLarge,
                        color = goldCore,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "$personaTitle  /  $voiceName",
                        style = MaterialTheme.typography.labelSmall,
                        color = paleGold.copy(alpha = 0.7f),
                    )
                }

                FilledTonalIconButton(
                    onClick = { showTranscripts = !showTranscripts },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (showTranscripts) goldCore else Color(0xFF241A08),
                        contentColor = if (showTranscripts) Color.Black else goldCore,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = "Toggle Live Transcript",
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Golden Holographic Neural Core (Age of Ultron JARVIS style)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .size(if (showTranscripts) 200.dp else 290.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOrbClick,
                        )
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f

                    // Golden plasma backdrop
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                goldCore.copy(alpha = 0.45f),
                                deepAmber.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = maxR,
                        ),
                        radius = maxR,
                        center = center,
                    )

                    // Neural node web
                    val nodeCount = 14
                    val nodes = List(nodeCount) { idx ->
                        val angle = (idx.toFloat() / nodeCount) * (2f * PI).toFloat() + phase * if (idx % 2 == 0) 0.4f else -0.3f
                        val dist = maxR * (if (idx % 2 == 0) 0.62f else 0.38f) * pulse
                        Offset(center.x + cos(angle) * dist, center.y + sin(angle) * dist)
                    }

                    for (i in nodes.indices) {
                        val next = nodes[(i + 1) % nodes.size]
                        val across = nodes[(i + 5) % nodes.size]
                        drawLine(
                            color = goldCore.copy(alpha = 0.42f),
                            start = nodes[i],
                            end = next,
                            strokeWidth = 2f,
                        )
                        drawLine(
                            color = deepAmber.copy(alpha = 0.28f),
                            start = nodes[i],
                            end = across,
                            strokeWidth = 1.5f,
                        )
                    }

                    nodes.forEachIndexed { idx, pt ->
                        drawCircle(
                            color = if (idx % 2 == 0) paleGold else goldCore,
                            radius = if (status == LiveSessionStatus.LISTENING) 7f else 5f,
                            center = pt,
                        )
                    }

                    // Rotating orbital rings
                    val r1 = Size(maxR * 1.72f, maxR * 1.72f)
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color.Transparent, goldCore, paleGold, Color.Transparent), center),
                        startAngle = Math.toDegrees(phase.toDouble()).toFloat(),
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = Offset(center.x - r1.width / 2f, center.y - r1.height / 2f),
                        size = r1,
                        style = Stroke(width = 4f, cap = StrokeCap.Round),
                    )
                    val r2 = Size(maxR * 1.25f, maxR * 1.25f)
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color.Transparent, deepAmber, goldCore, Color.Transparent), center),
                        startAngle = -Math.toDegrees(phase.toDouble()).toFloat() * 1.4f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(center.x - r2.width / 2f, center.y - r2.height / 2f),
                        size = r2,
                        style = Stroke(width = 3f, cap = StrokeCap.Round),
                    )

                    // Bright golden nucleus
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, paleGold, goldCore, deepAmber),
                            center = center,
                            radius = maxR * 0.24f * pulse,
                        ),
                        radius = maxR * 0.20f * pulse,
                        center = center,
                    )
                }
            }

            // Status banner
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = paleGold,
                textAlign = TextAlign.Center,
            )
            if (activeModelName != null) {
                Text(
                    text = activeModelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = goldCore.copy(alpha = 0.8f),
                )
            }

            // Optional Live Transcript Panel
            AnimatedVisibility(visible = showTranscripts && transcripts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1A1205).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, goldCore.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .padding(top = 12.dp),
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(transcripts.takeLast(8), key = { it.id }) { item ->
                            val prefix = when (item.speaker) {
                                Speaker.USER -> "You: "
                                Speaker.ASSISTANT -> "Aura: "
                                Speaker.SYSTEM -> "[${item.toolBadge ?: "Action"}] "
                            }
                            Text(
                                text = prefix + item.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.speaker == Speaker.USER) paleGold else goldCore,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Controls bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (status == LiveSessionStatus.LISTENING || status == LiveSessionStatus.MUTED) {
                    OutlinedButton(
                        onClick = onToggleMute,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, goldCore),
                    ) {
                        Icon(
                            imageVector = if (status == LiveSessionStatus.MUTED) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            contentDescription = null,
                            tint = goldCore,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (status == LiveSessionStatus.MUTED) "Unmute" else "Mute", color = paleGold)
                    }

                    FilledTonalIconButton(
                        onClick = onReconnect,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xFF2A1D06),
                            contentColor = goldCore,
                        ),
                    ) {
                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Reconnect")
                    }

                    Button(
                        onClick = onStopLive,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE11D48),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(imageVector = Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terminate")
                    }
                } else {
                    Button(
                        onClick = onOrbClick,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = goldCore,
                            contentColor = Color.Black,
                        ),
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(52.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (status == LiveSessionStatus.CONNECTING) "Connecting…" else "Initialize Neural Core",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
