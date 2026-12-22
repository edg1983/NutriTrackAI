package com.example.nutritrack

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedMascotAvatar(
    species: MascotSpecies,
    mood: MascotMood,
    modifier: Modifier = Modifier,
    onPetTap: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val infinite = rememberInfiniteTransition(label = "mascot_idle")

    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    MascotMood.CHEERING -> 700
                    MascotMood.HUNGRY -> 1400
                    MascotMood.SLEEPY -> 3200
                    else -> 2200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath"
    )

    val tailSpeed = when (mood) {
        MascotMood.CHEERING -> 380
        MascotMood.HAPPY -> 850
        MascotMood.SLEEPY -> 2400
        else -> 1100
    }
    val tailAngle by infinite.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(tailSpeed, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tail"
    )

    val blinkCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )
    val isBlinking = blinkCycle > 0.92f

    val rumbleJitter by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(140, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rumble"
    )

    val floatCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "float_fx"
    )

    val jumpProgress = remember { Animatable(0f) }
    val petHeartsProgress = remember { Animatable(0f) }
    var isPetExcited by remember { mutableStateOf(false) }

    val clickableModifier = if (onPetTap != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) {
            onPetTap()
            scope.launch {
                isPetExcited = true
                launch {
                    petHeartsProgress.snapTo(0f)
                    petHeartsProgress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
                    petHeartsProgress.snapTo(0f)
                    isPetExcited = false
                }
                jumpProgress.snapTo(0f)
                jumpProgress.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                jumpProgress.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 360f))
            }
        }
    } else Modifier

    val effectiveMood = if (isPetExcited) MascotMood.CHEERING else mood

    Box(modifier = modifier.then(clickableModifier), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            val breathWave = sin(breathPhase.toDouble()).toFloat()
            val cheerBounce = if (effectiveMood == MascotMood.CHEERING) {
                kotlin.math.abs(breathWave) * h * 0.055f
            } else {
                0f
            }
            val jumpLift = jumpProgress.value * h * 0.14f
            val totalLift = cheerBounce + jumpLift

            val bobY = breathWave * h * 0.015f - totalLift
            val squashX = 1f + breathWave * 0.018f - jumpProgress.value * 0.05f
            val squashY = 1f - breathWave * 0.018f + jumpProgress.value * 0.06f

            val isHungry = effectiveMood == MascotMood.HUNGRY || effectiveMood == MascotMood.WAITING_FOR_MEAL
            val jitterX = if (effectiveMood == MascotMood.HUNGRY) rumbleJitter * w * 0.008f else 0f

            // Ground shadow
            val shadowScale = (1f - (totalLift / (h * 0.35f))).coerceIn(0.65f, 1.05f)
            drawOval(
                color = Color(0x221C2434),
                topLeft = Offset(cx - w * 0.28f * shadowScale, h * 0.855f),
                size = Size(w * 0.56f * shadowScale, h * 0.095f * shadowScale)
            )

            translate(left = jitterX, top = bobY) {
                scale(scaleX = squashX, scaleY = squashY, pivot = Offset(cx, h * 0.82f)) {
                    // Draw tail behind body
                    drawMascotTail(species, tailAngle, w, h)

                    // Palette per species
                    val bodyColor = when (species) {
                        MascotSpecies.RACCOON -> Color(0xFF7B8794)
                        MascotSpecies.FOX -> Color(0xFFF97316)
                        MascotSpecies.PANDA -> Color(0xFFFFFFFF)
                    }
                    val accentDark = when (species) {
                        MascotSpecies.RACCOON -> Color(0xFF2D3748)
                        MascotSpecies.FOX -> Color(0xFF3E2723)
                        MascotSpecies.PANDA -> Color(0xFF27272A)
                    }
                    val bellyColor = when (species) {
                        MascotSpecies.RACCOON -> Color(0xFFF3EFEA)
                        MascotSpecies.FOX -> Color(0xFFFFF5EB)
                        MascotSpecies.PANDA -> Color(0xFFFFFFFF)
                    }
                    val outlineColor = Color(0xFF2B2D42)
                    val strokeW = (w * 0.022f).coerceAtLeast(1.8f)

                    // Chubby body
                    val bodyWidthFactor = if (effectiveMood == MascotMood.STUFFED) 0.58f else 0.50f
                    val bodyLeft = cx - w * (bodyWidthFactor / 2f)
                    val bodyTop = h * 0.50f
                    val bodyW = w * bodyWidthFactor
                    val bodyH = h * 0.38f

                    // Feet
                    drawOval(
                        color = accentDark,
                        topLeft = Offset(cx - w * 0.20f, h * 0.80f),
                        size = Size(w * 0.16f, h * 0.10f)
                    )
                    drawOval(
                        color = accentDark,
                        topLeft = Offset(cx + w * 0.04f, h * 0.80f),
                        size = Size(w * 0.16f, h * 0.10f)
                    )

                    // Torso
                    drawOval(
                        color = bodyColor,
                        topLeft = Offset(bodyLeft, bodyTop),
                        size = Size(bodyW, bodyH)
                    )
                    if (species == MascotSpecies.PANDA) {
                        // Classic panda shoulder band
                        drawArc(
                            color = accentDark,
                            startAngle = 190f,
                            sweepAngle = 160f,
                            useCenter = true,
                            topLeft = Offset(bodyLeft - w * 0.01f, bodyTop - h * 0.01f),
                            size = Size(bodyW + w * 0.02f, bodyH * 0.55f)
                        )
                    }
                    drawOval(
                        color = outlineColor,
                        topLeft = Offset(bodyLeft, bodyTop),
                        size = Size(bodyW, bodyH),
                        style = Stroke(width = strokeW)
                    )

                    // Belly patch
                    val bellyW = bodyW * 0.66f
                    val bellyH = bodyH * 0.62f
                    drawOval(
                        color = bellyColor,
                        topLeft = Offset(cx - bellyW / 2f, bodyTop + bodyH * 0.22f),
                        size = Size(bellyW, bellyH)
                    )

                    // Draw paws / arms based on mood
                    drawMascotArms(
                        species = species,
                        mood = effectiveMood,
                        accentDark = accentDark,
                        outlineColor = outlineColor,
                        strokeW = strokeW,
                        wavePhase = breathPhase,
                        w = w,
                        h = h
                    )

                    // Ears (behind head top)
                    drawMascotEars(
                        species = species,
                        bodyColor = bodyColor,
                        accentDark = accentDark,
                        outlineColor = outlineColor,
                        strokeW = strokeW,
                        earTwitch = sin(breathPhase.toDouble() * 1.5).toFloat() * 4f,
                        w = w,
                        h = h
                    )

                    // Head
                    val headW = w * 0.64f
                    val headH = h * 0.45f
                    val headLeft = cx - headW / 2f
                    val headTop = h * 0.14f

                    drawOval(
                        color = bodyColor,
                        topLeft = Offset(headLeft, headTop),
                        size = Size(headW, headH)
                    )

                    // Species-specific facial markings
                    when (species) {
                        MascotSpecies.RACCOON -> {
                            // Cream brow tufts & cheeks
                            drawOval(
                                color = Color(0xFFF3EFEA),
                                topLeft = Offset(headLeft + headW * 0.02f, headTop + headH * 0.42f),
                                size = Size(headW * 0.96f, headH * 0.56f)
                            )
                            // Dark bandit mask
                            drawOval(
                                color = Color(0xFF2D3748),
                                topLeft = Offset(headLeft + headW * 0.07f, headTop + headH * 0.28f),
                                size = Size(headW * 0.40f, headH * 0.34f)
                            )
                            drawOval(
                                color = Color(0xFF2D3748),
                                topLeft = Offset(headLeft + headW * 0.53f, headTop + headH * 0.28f),
                                size = Size(headW * 0.40f, headH * 0.34f)
                            )
                            // Cream nose bridge
                            drawOval(
                                color = Color(0xFFF3EFEA),
                                topLeft = Offset(cx - headW * 0.08f, headTop + headH * 0.14f),
                                size = Size(headW * 0.16f, headH * 0.38f)
                            )
                            // Snout oval
                            drawOval(
                                color = Color(0xFFFFFFFF),
                                topLeft = Offset(cx - headW * 0.21f, headTop + headH * 0.56f),
                                size = Size(headW * 0.42f, headH * 0.32f)
                            )
                        }
                        MascotSpecies.FOX -> {
                            // Fluffy cream cheeks & lower muzzle
                            val cheekPath = Path().apply {
                                moveTo(headLeft + headW * 0.01f, headTop + headH * 0.55f)
                                quadraticTo(cx - headW * 0.20f, headTop + headH * 0.38f, cx, headTop + headH * 0.60f)
                                quadraticTo(cx + headW * 0.20f, headTop + headH * 0.38f, headLeft + headW * 0.99f, headTop + headH * 0.55f)
                                quadraticTo(headLeft + headW * 0.85f, headTop + headH * 0.98f, cx, headTop + headH * 0.98f)
                                quadraticTo(headLeft + headW * 0.15f, headTop + headH * 0.98f, headLeft + headW * 0.01f, headTop + headH * 0.55f)
                                close()
                            }
                            drawPath(cheekPath, color = Color(0xFFFFF5EB))
                        }
                        MascotSpecies.PANDA -> {
                            // Cute tilted charcoal eye patches
                            rotate(degrees = -16f, pivot = Offset(cx - headW * 0.22f, headTop + headH * 0.47f)) {
                                drawOval(
                                    color = Color(0xFF27272A),
                                    topLeft = Offset(cx - headW * 0.34f, headTop + headH * 0.33f),
                                    size = Size(headW * 0.24f, headH * 0.30f)
                                )
                            }
                            rotate(degrees = 16f, pivot = Offset(cx + headW * 0.22f, headTop + headH * 0.47f)) {
                                drawOval(
                                    color = Color(0xFF27272A),
                                    topLeft = Offset(cx + headW * 0.10f, headTop + headH * 0.33f),
                                    size = Size(headW * 0.24f, headH * 0.30f)
                                )
                            }
                        }
                    }

                    // Head outline
                    drawOval(
                        color = outlineColor,
                        topLeft = Offset(headLeft, headTop),
                        size = Size(headW, headH),
                        style = Stroke(width = strokeW)
                    )

                    // Rosy blush cheeks
                    val cheekAlpha = if (effectiveMood == MascotMood.CHEERING || effectiveMood == MascotMood.HAPPY || effectiveMood == MascotMood.STUFFED) 0.55f else 0.30f
                    drawOval(
                        color = Color(0xFFFF8FAB).copy(alpha = cheekAlpha),
                        topLeft = Offset(headLeft + headW * 0.08f, headTop + headH * 0.59f),
                        size = Size(headW * 0.16f, headH * 0.11f)
                    )
                    drawOval(
                        color = Color(0xFFFF8FAB).copy(alpha = cheekAlpha),
                        topLeft = Offset(headLeft + headW * 0.76f, headTop + headH * 0.59f),
                        size = Size(headW * 0.16f, headH * 0.11f)
                    )

                    // Eyes
                    val leftEye = Offset(cx - headW * 0.21f, headTop + headH * 0.45f)
                    val rightEye = Offset(cx + headW * 0.21f, headTop + headH * 0.45f)
                    val eyeColor = if (species == MascotSpecies.RACCOON || species == MascotSpecies.PANDA) Color.White else Color(0xFF1F2937)
                    val pupilColor = Color(0xFF1C2434)
                    val eyeR = headW * 0.072f

                    drawMascotEyes(
                        mood = effectiveMood,
                        isBlinking = isBlinking,
                        leftEye = leftEye,
                        rightEye = rightEye,
                        eyeR = eyeR,
                        baseColor = eyeColor,
                        pupilColor = pupilColor,
                        strokeW = strokeW * 1.15f
                    )

                    // Cute button nose
                    drawOval(
                        color = Color(0xFF2B2D42),
                        topLeft = Offset(cx - headW * 0.068f, headTop + headH * 0.58f),
                        size = Size(headW * 0.136f, headH * 0.10f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.65f),
                        radius = headW * 0.02f,
                        center = Offset(cx - headW * 0.02f, headTop + headH * 0.615f)
                    )

                    // Mouth
                    drawMascotMouth(
                        mood = effectiveMood,
                        cx = cx,
                        mouthY = headTop + headH * 0.72f,
                        headW = headW,
                        outlineColor = outlineColor,
                        strokeW = strokeW * 0.9f
                    )

                    // Hungry tummy rumble waves
                    if (isHungry) {
                        val rumbleAlpha = 0.45f + 0.45f * kotlin.math.abs(sin(breathPhase.toDouble() * 2.5)).toFloat()
                        val waveOffset = sin(breathPhase.toDouble() * 4.0).toFloat() * w * 0.015f
                        drawArc(
                            color = NutriTrackColors.AccentCoral.copy(alpha = rumbleAlpha),
                            startAngle = 140f,
                            sweepAngle = 80f,
                            useCenter = false,
                            topLeft = Offset(bodyLeft - w * 0.10f + waveOffset, bodyTop + bodyH * 0.30f),
                            size = Size(w * 0.10f, bodyH * 0.40f),
                            style = Stroke(width = strokeW * 0.9f, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = NutriTrackColors.AccentCoral.copy(alpha = rumbleAlpha),
                            startAngle = -40f,
                            sweepAngle = 80f,
                            useCenter = false,
                            topLeft = Offset(bodyLeft + bodyW - waveOffset, bodyTop + bodyH * 0.30f),
                            size = Size(w * 0.10f, bodyH * 0.40f),
                            style = Stroke(width = strokeW * 0.9f, cap = StrokeCap.Round)
                        )
                    }

                    // Mood sparkles / Sleepy dots
                    if (effectiveMood == MascotMood.CHEERING) {
                        val sparkleColor = NutriTrackColors.XpGold
                        val orbit = floatCycle * 2f * PI.toFloat()
                        for (i in 0..3) {
                            val angle = orbit + i * (PI.toFloat() / 2f)
                            val sx = cx + cos(angle) * w * 0.42f
                            val sy = h * 0.34f + sin(angle) * h * 0.22f
                            drawSparkle(Offset(sx, sy), w * 0.045f, if (i % 2 == 0) sparkleColor else NutriTrackColors.HeartPink)
                        }
                    } else if (effectiveMood == MascotMood.SLEEPY) {
                        val drift = floatCycle * h * 0.14f
                        val alpha = (1f - floatCycle).coerceIn(0f, 1f)
                        drawCircle(
                            color = NutriTrackColors.MacroFat.copy(alpha = alpha * 0.7f),
                            radius = w * 0.028f,
                            center = Offset(cx + w * 0.30f, h * 0.18f - drift)
                        )
                        drawCircle(
                            color = NutriTrackColors.WaterCyan.copy(alpha = alpha * 0.55f),
                            radius = w * 0.042f,
                            center = Offset(cx + w * 0.38f, h * 0.10f - drift * 0.8f)
                        )
                    }
                }
            }

            // Tap-to-pet floating hearts burst
            if (petHeartsProgress.value > 0f) {
                val p = petHeartsProgress.value
                val alpha = (1f - p).coerceIn(0f, 1f)
                val offsets = listOf(-0.28f to -0.18f, 0.28f to -0.22f, 0.0f to -0.34f)
                offsets.forEachIndexed { idx, (ox, oy) ->
                    val driftX = ox * w * (0.6f + p * 0.6f)
                    val driftY = oy * h * (0.5f + p * 0.9f)
                    drawMiniHeart(
                        center = Offset(cx + driftX, h * 0.35f + driftY),
                        size = w * (0.075f - idx * 0.008f),
                        color = (if (idx == 2) NutriTrackColors.XpGold else NutriTrackColors.HeartPink).copy(alpha = alpha)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawMascotTail(
    species: MascotSpecies,
    tailAngle: Float,
    w: Float,
    h: Float
) {
    val pivot = Offset(w * 0.66f, h * 0.74f)
    val outline = Color(0xFF2B2D42)
    val strokeW = (w * 0.02f).coerceAtLeast(1.6f)

    rotate(degrees = tailAngle, pivot = pivot) {
        when (species) {
            MascotSpecies.RACCOON -> {
                val tailRectTopLeft = Offset(w * 0.64f, h * 0.56f)
                val tailSize = Size(w * 0.26f, h * 0.22f)
                rotate(degrees = -28f, pivot = Offset(w * 0.77f, h * 0.67f)) {
                    drawOval(color = Color(0xFF7B8794), topLeft = tailRectTopLeft, size = tailSize)
                    // Striped bands
                    drawRoundRect(
                        color = Color(0xFF2D3748),
                        topLeft = Offset(w * 0.70f, h * 0.57f),
                        size = Size(w * 0.048f, h * 0.20f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = Color(0xFF2D3748),
                        topLeft = Offset(w * 0.80f, h * 0.58f),
                        size = Size(w * 0.052f, h * 0.18f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawOval(
                        color = outline,
                        topLeft = tailRectTopLeft,
                        size = tailSize,
                        style = Stroke(width = strokeW)
                    )
                }
            }
            MascotSpecies.FOX -> {
                rotate(degrees = -32f, pivot = Offset(w * 0.78f, h * 0.66f)) {
                    drawOval(
                        color = Color(0xFFF97316),
                        topLeft = Offset(w * 0.64f, h * 0.55f),
                        size = Size(w * 0.29f, h * 0.22f)
                    )
                    // Fluffy cream tip
                    drawOval(
                        color = Color(0xFFFFF5EB),
                        topLeft = Offset(w * 0.81f, h * 0.57f),
                        size = Size(w * 0.12f, h * 0.18f)
                    )
                    drawOval(
                        color = outline,
                        topLeft = Offset(w * 0.64f, h * 0.55f),
                        size = Size(w * 0.29f, h * 0.22f),
                        style = Stroke(width = strokeW)
                    )
                }
            }
            MascotSpecies.PANDA -> {
                drawCircle(
                    color = Color(0xFF27272A),
                    radius = w * 0.085f,
                    center = Offset(w * 0.73f, h * 0.74f)
                )
            }
        }
    }
}

private fun DrawScope.drawMascotEars(
    species: MascotSpecies,
    bodyColor: Color,
    accentDark: Color,
    outlineColor: Color,
    strokeW: Float,
    earTwitch: Float,
    w: Float,
    h: Float
) {
    val cx = w * 0.5f
    when (species) {
        MascotSpecies.RACCOON -> {
            val leftPivot = Offset(cx - w * 0.24f, h * 0.23f)
            val rightPivot = Offset(cx + w * 0.24f, h * 0.23f)
            rotate(degrees = -18f + earTwitch, pivot = leftPivot) {
                drawOval(color = bodyColor, topLeft = Offset(cx - w * 0.34f, h * 0.06f), size = Size(w * 0.20f, h * 0.21f))
                drawOval(color = Color(0xFFFFB4C6), topLeft = Offset(cx - w * 0.295f, h * 0.105f), size = Size(w * 0.11f, h * 0.12f))
                drawOval(color = outlineColor, topLeft = Offset(cx - w * 0.34f, h * 0.06f), size = Size(w * 0.20f, h * 0.21f), style = Stroke(strokeW))
            }
            rotate(degrees = 18f - earTwitch, pivot = rightPivot) {
                drawOval(color = bodyColor, topLeft = Offset(cx + w * 0.14f, h * 0.06f), size = Size(w * 0.20f, h * 0.21f))
                drawOval(color = Color(0xFFFFB4C6), topLeft = Offset(cx + w * 0.185f, h * 0.105f), size = Size(w * 0.11f, h * 0.12f))
                drawOval(color = outlineColor, topLeft = Offset(cx + w * 0.14f, h * 0.06f), size = Size(w * 0.20f, h * 0.21f), style = Stroke(strokeW))
            }
        }
        MascotSpecies.FOX -> {
            val leftEar = Path().apply {
                moveTo(cx - w * 0.31f, h * 0.27f)
                lineTo(cx - w * 0.29f, h * 0.03f)
                lineTo(cx - w * 0.09f, h * 0.20f)
                close()
            }
            val rightEar = Path().apply {
                moveTo(cx + w * 0.31f, h * 0.27f)
                lineTo(cx + w * 0.29f, h * 0.03f)
                lineTo(cx + w * 0.09f, h * 0.20f)
                close()
            }
            rotate(degrees = earTwitch, pivot = Offset(cx - w * 0.20f, h * 0.22f)) {
                drawPath(leftEar, color = Color(0xFFF97316))
                val innerL = Path().apply {
                    moveTo(cx - w * 0.27f, h * 0.23f)
                    lineTo(cx - w * 0.26f, h * 0.09f)
                    lineTo(cx - w * 0.14f, h * 0.20f)
                    close()
                }
                drawPath(innerL, color = Color(0xFFFFE5D0))
                val tipL = Path().apply {
                    moveTo(cx - w * 0.30f, h * 0.12f)
                    lineTo(cx - w * 0.29f, h * 0.03f)
                    lineTo(cx - w * 0.22f, h * 0.09f)
                    close()
                }
                drawPath(tipL, color = accentDark)
                drawPath(leftEar, color = outlineColor, style = Stroke(strokeW, join = StrokeJoin.Round))
            }
            rotate(degrees = -earTwitch, pivot = Offset(cx + w * 0.20f, h * 0.22f)) {
                drawPath(rightEar, color = Color(0xFFF97316))
                val innerR = Path().apply {
                    moveTo(cx + w * 0.27f, h * 0.23f)
                    lineTo(cx + w * 0.26f, h * 0.09f)
                    lineTo(cx + w * 0.14f, h * 0.20f)
                    close()
                }
                drawPath(innerR, color = Color(0xFFFFE5D0))
                val tipR = Path().apply {
                    moveTo(cx + w * 0.30f, h * 0.12f)
                    lineTo(cx + w * 0.29f, h * 0.03f)
                    lineTo(cx + w * 0.22f, h * 0.09f)
                    close()
                }
                drawPath(tipR, color = accentDark)
                drawPath(rightEar, color = outlineColor, style = Stroke(strokeW, join = StrokeJoin.Round))
            }
        }
        MascotSpecies.PANDA -> {
            drawCircle(color = accentDark, radius = w * 0.12f, center = Offset(cx - w * 0.25f, h * 0.16f))
            drawCircle(color = Color(0xFF3F3F46), radius = w * 0.055f, center = Offset(cx - w * 0.25f, h * 0.16f))
            drawCircle(color = accentDark, radius = w * 0.12f, center = Offset(cx + w * 0.25f, h * 0.16f))
            drawCircle(color = Color(0xFF3F3F46), radius = w * 0.055f, center = Offset(cx + w * 0.25f, h * 0.16f))
        }
    }
}

private fun DrawScope.drawMascotArms(
    species: MascotSpecies,
    mood: MascotMood,
    accentDark: Color,
    outlineColor: Color,
    strokeW: Float,
    wavePhase: Float,
    w: Float,
    h: Float
) {
    val cx = w * 0.5f
    val pawColor = if (species == MascotSpecies.PANDA) Color(0xFF27272A) else accentDark

    when (mood) {
        MascotMood.CHEERING -> {
            rotate(degrees = -135f + sin(wavePhase.toDouble()).toFloat() * 14f, pivot = Offset(cx - w * 0.22f, h * 0.60f)) {
                drawOval(color = pawColor, topLeft = Offset(cx - w * 0.30f, h * 0.55f), size = Size(w * 0.13f, h * 0.22f))
                drawOval(color = outlineColor, topLeft = Offset(cx - w * 0.30f, h * 0.55f), size = Size(w * 0.13f, h * 0.22f), style = Stroke(strokeW * 0.8f))
            }
            rotate(degrees = 135f - sin(wavePhase.toDouble()).toFloat() * 14f, pivot = Offset(cx + w * 0.22f, h * 0.60f)) {
                drawOval(color = pawColor, topLeft = Offset(cx + w * 0.17f, h * 0.55f), size = Size(w * 0.13f, h * 0.22f))
                drawOval(color = outlineColor, topLeft = Offset(cx + w * 0.17f, h * 0.55f), size = Size(w * 0.13f, h * 0.22f), style = Stroke(strokeW * 0.8f))
            }
        }
        MascotMood.HAPPY -> {
            // Left paw relaxed
            rotate(degrees = 18f, pivot = Offset(cx - w * 0.22f, h * 0.60f)) {
                drawOval(color = pawColor, topLeft = Offset(cx - w * 0.29f, h * 0.56f), size = Size(w * 0.12f, h * 0.20f))
            }
            // Right paw waving warmly
            rotate(degrees = -120f + sin(wavePhase.toDouble() * 2.0).toFloat() * 16f, pivot = Offset(cx + w * 0.22f, h * 0.60f)) {
                drawOval(color = pawColor, topLeft = Offset(cx + w * 0.17f, h * 0.54f), size = Size(w * 0.12f, h * 0.22f))
            }
        }
        else -> {
            // Both paws gently hugging tummy
            rotate(degrees = -28f, pivot = Offset(cx - w * 0.20f, h * 0.63f)) {
                drawOval(color = pawColor, topLeft = Offset(cx - w * 0.24f, h * 0.60f), size = Size(w * 0.13f, h * 0.18f))
            }
            rotate(degrees = 28f, pivot = Offset(cx + w * 0.20f, h * 0.63f)) {
                drawOval(color = pawColor, topLeft = Offset(cx + w * 0.11f, h * 0.60f), size = Size(w * 0.13f, h * 0.18f))
            }
        }
    }
}

private fun DrawScope.drawMascotEyes(
    mood: MascotMood,
    isBlinking: Boolean,
    leftEye: Offset,
    rightEye: Offset,
    eyeR: Float,
    baseColor: Color,
    pupilColor: Color,
    strokeW: Float
) {
    if (mood == MascotMood.CHEERING || mood == MascotMood.STUFFED) {
        // Joyful ^ ^ curved arcs
        listOf(leftEye, rightEye).forEach { eye ->
            drawArc(
                color = baseColor,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(eye.x - eyeR, eye.y - eyeR * 0.55f),
                size = Size(eyeR * 2f, eyeR * 1.6f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        return
    }

    if (isBlinking || mood == MascotMood.SLEEPY) {
        listOf(leftEye, rightEye).forEach { eye ->
            drawArc(
                color = baseColor,
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(eye.x - eyeR, eye.y - eyeR * 0.45f),
                size = Size(eyeR * 2f, eyeR * 1.2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        return
    }

    val scale = if (mood == MascotMood.HUNGRY) 1.18f else 1.0f
    listOf(leftEye, rightEye).forEach { eye ->
        if (baseColor == Color.White) {
            // Panda / Raccoon bright sclera around cute glossy pupil
            drawCircle(color = Color.White, radius = eyeR * scale * 1.02f, center = eye)
            drawCircle(color = pupilColor, radius = eyeR * scale * 0.72f, center = eye.copy(y = eye.y + eyeR * 0.05f))
        } else {
            drawCircle(color = pupilColor, radius = eyeR * scale * 0.96f, center = eye)
        }
        // Glossy catchlights
        drawCircle(
            color = Color.White,
            radius = eyeR * scale * 0.30f,
            center = Offset(eye.x - eyeR * 0.28f, eye.y - eyeR * 0.25f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = eyeR * scale * 0.14f,
            center = Offset(eye.x + eyeR * 0.26f, eye.y + eyeR * 0.22f)
        )
    }
}

private fun DrawScope.drawMascotMouth(
    mood: MascotMood,
    cx: Float,
    mouthY: Float,
    headW: Float,
    outlineColor: Color,
    strokeW: Float
) {
    when (mood) {
        MascotMood.CHEERING -> {
            drawArc(
                color = outlineColor,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - headW * 0.13f, mouthY - headW * 0.05f),
                size = Size(headW * 0.26f, headW * 0.18f)
            )
            drawOval(
                color = Color(0xFFFF758F),
                topLeft = Offset(cx - headW * 0.065f, mouthY + headW * 0.03f),
                size = Size(headW * 0.13f, headW * 0.08f)
            )
        }
        MascotMood.HUNGRY, MascotMood.WAITING_FOR_MEAL -> {
            // Little pleading wavy/open mouth
            drawArc(
                color = outlineColor,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx - headW * 0.08f, mouthY - headW * 0.01f),
                size = Size(headW * 0.16f, headW * 0.10f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        MascotMood.SLEEPY -> {
            drawCircle(
                color = outlineColor,
                radius = headW * 0.042f,
                center = Offset(cx, mouthY + headW * 0.025f),
                style = Stroke(width = strokeW)
            )
        }
        else -> {
            // Sweet cat-like "w" smile
            drawArc(
                color = outlineColor,
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx - headW * 0.11f, mouthY - headW * 0.04f),
                size = Size(headW * 0.11f, headW * 0.09f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                color = outlineColor,
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx, mouthY - headW * 0.04f),
                size = Size(headW * 0.11f, headW * 0.09f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawMiniHeart(center: Offset, size: Float, color: Color) {
    val r = size * 0.5f
    val path = Path().apply {
        moveTo(center.x, center.y + r * 0.9f)
        cubicTo(center.x - r * 1.4f, center.y + r * 0.1f, center.x - r * 1.2f, center.y - r * 1.0f, center.x, center.y - r * 0.25f)
        cubicTo(center.x + r * 1.2f, center.y - r * 1.0f, center.x + r * 1.4f, center.y + r * 0.1f, center.x, center.y + r * 0.9f)
        close()
    }
    drawPath(path, color = color)
}

@Composable
fun MascotMiniBadge(
    species: MascotSpecies,
    modifier: Modifier = Modifier,
    backgroundColor: Color = when (species) {
        MascotSpecies.RACCOON -> NutriTrackColors.SurfaceLavender
        MascotSpecies.FOX -> NutriTrackColors.SurfacePeach
        MascotSpecies.PANDA -> NutriTrackColors.SurfaceMint
    }
) {
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        AnimatedMascotAvatar(
            species = species,
            mood = MascotMood.HAPPY,
            modifier = Modifier.size(38.dp)
        )
    }
}

@Composable
fun MascotCompanionCard(
    species: MascotSpecies,
    status: MascotStatus,
    onCtaClick: (MealSlot) -> Unit,
    onSwitchPetClick: () -> Unit
) {
    val petQuips = remember(status.petName) {
        listOf(
            "Hehe, tickles! Keep logging!",
            "You're the best hooman! 💚",
            "High-paw for healthy habits!",
            "More veggies, more energy! ✨"
        )
    }
    var quipText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val isUrgent = status.mood == MascotMood.HUNGRY || status.mood == MascotMood.WAITING_FOR_MEAL
    val cardGradient = when (status.mood) {
        MascotMood.CHEERING -> Brush.linearGradient(listOf(Color(0xFFD9F99D), Color(0xFFCCFBF1)))
        MascotMood.HUNGRY -> Brush.linearGradient(listOf(Color(0xFFFFEDD5), Color(0xFFFFE4E6)))
        MascotMood.WAITING_FOR_MEAL -> Brush.linearGradient(listOf(Color(0xFFFEF3C7), Color(0xFFE0F2FE)))
        MascotMood.STUFFED -> Brush.linearGradient(listOf(Color(0xFFF3E8FF), Color(0xFFFFF1F2)))
        MascotMood.SLEEPY -> Brush.linearGradient(listOf(Color(0xFFE0E7FF), Color(0xFFF3E8FF)))
        MascotMood.HAPPY -> Brush.linearGradient(listOf(Color(0xFFDCFCE7), Color(0xFFE0F2FE)))
    }

    Card(
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.8f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardGradient)
        ) {
            // Subtle decorative bubbles
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = size.minDimension * 0.42f,
                    center = Offset(size.width * 0.14f, size.height * 0.2f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f),
                    radius = size.minDimension * 0.30f,
                    center = Offset(size.width * 0.90f, size.height * 0.82f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left column: animated mascot + switch tag
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(124.dp)
                ) {
                    AnimatedMascotAvatar(
                        species = species,
                        mood = status.mood,
                        modifier = Modifier.size(116.dp),
                        onPetTap = {
                            quipText = petQuips.random()
                            scope.launch {
                                delay(2200)
                                quipText = null
                            }
                        }
                    )
                    Surface(
                        onClick = onSwitchPetClick,
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, NutriTrackColors.BorderSoft)
                    ) {
                        Text(
                            text = "${species.emoji} ${status.petName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = NutriTrackColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Right column: speech bubble + hearts + XP + CTA
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomEnd = 18.dp,
                            bottomStart = 6.dp
                        ),
                        color = Color.White.copy(alpha = 0.95f),
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, Color.White)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = quipText ?: status.headline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = NutriTrackColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (quipText != null) "Tap me anytime for a boost!" else status.speechBubble,
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 16.sp,
                                color = NutriTrackColors.TextSecondary
                            )
                        }
                    }

                    // 5 Health Hearts + XP mini bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(5) { idx ->
                                Icon(
                                    imageVector = if (idx < status.heartsFilled) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (idx < status.heartsFilled) NutriTrackColors.HeartPink else NutriTrackColors.HeartPink.copy(alpha = 0.35f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = NutriTrackColors.XpGold.copy(alpha = 0.18f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    tint = NutriTrackColors.XpGold,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Lv.${status.level}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E)
                                )
                            }
                        }
                    }

                    val xpFrac = (status.xpInLevel.toFloat() / status.xpForNextLevel.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val animatedXp by animateFloatAsState(xpFrac, tween(600), label = "xp_bar")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { animatedXp },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = NutriTrackColors.XpGold,
                            trackColor = Color.White.copy(alpha = 0.7f)
                        )
                        Text(
                            text = "${status.xpInLevel}/${status.xpForNextLevel}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = NutriTrackColors.TextSecondary
                        )
                    }

                    if (status.ctaLabel != null) {
                        Button(
                            onClick = { onCtaClick(status.suggestedSlot) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isUrgent) NutriTrackColors.AccentCoral else NutriTrackColors.PrimaryEmerald
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Restaurant,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = status.ctaLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class ConfettiPiece(
    val xFraction: Float,
    val speed: Float,
    val drift: Float,
    val sizeDp: Float,
    val color: Color,
    val rotationOffset: Float,
    val isCircle: Boolean
)

@Composable
fun MealLoggedCelebrationOverlay(
    visible: Boolean,
    xpGained: Int,
    mascotName: String,
    onDismiss: () -> Unit
) {
    val progress = remember { Animatable(0f) }

    val pieces = remember {
        val palette = listOf(
            NutriTrackColors.PrimaryEmeraldBright,
            NutriTrackColors.AccentCoral,
            NutriTrackColors.XpGold,
            NutriTrackColors.HeartPink,
            NutriTrackColors.WaterCyan,
            NutriTrackColors.MacroFat
        )
        List(34) { idx ->
            ConfettiPiece(
                xFraction = ((idx * 37) % 100) / 100f,
                speed = 0.75f + ((idx * 17) % 50) / 100f,
                drift = (((idx * 23) % 100) - 50) / 50f,
                sizeDp = 7f + ((idx * 7) % 7),
                color = palette[idx % palette.size],
                rotationOffset = (idx * 41f) % 360f,
                isCircle = idx % 3 == 0
            )
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 2600, easing = LinearEasing))
            onDismiss()
        }
    }

    if (!visible) return

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = progress.value
            val alpha = (1f - ((p - 0.65f) / 0.35f).coerceIn(0f, 1f))
            pieces.forEach { piece ->
                val x = piece.xFraction * size.width + sin(p * 8f + piece.rotationOffset) * 28f * piece.drift
                val y = (-40f) + p * piece.speed * (size.height * 0.85f)
                val sz = piece.sizeDp.dp.toPx()
                rotate(degrees = piece.rotationOffset + p * 420f, pivot = Offset(x, y)) {
                    if (piece.isCircle) {
                        drawCircle(color = piece.color.copy(alpha = alpha), radius = sz * 0.5f, center = Offset(x, y))
                    } else {
                        drawRoundRect(
                            color = piece.color.copy(alpha = alpha),
                            topLeft = Offset(x - sz / 2f, y - sz * 0.35f),
                            size = Size(sz, sz * 0.7f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = progress.value in 0.02f..0.90f,
            enter = scaleIn(spring(dampingRatio = 0.55f)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = NutriTrackColors.TextPrimary,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🎉", fontSize = 18.sp)
                    Text(
                        text = "+$xpGained XP! $mascotName is thrilled!",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}
