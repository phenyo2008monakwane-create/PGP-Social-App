package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyBright
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOnSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LaunchSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeScale = remember { Animatable(0.45f) }
    val badgeAlpha = remember { Animatable(0f) }
    val bracketInset = remember { Animatable(42f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffset = remember { Animatable(24f) }
    val subtitleAlpha = remember { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "splash_pulse")
    val ringExpand by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.48f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_expand"
    )
    val ringFade by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_fade"
    )

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        launch {
            badgeAlpha.animateTo(1f, tween(380))
        }
        launch {
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            delay(140)
            bracketInset.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        launch {
            delay(280)
            titleAlpha.animateTo(1f, tween(420))
        }
        launch {
            delay(280)
            titleOffset.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
        }
        launch {
            delay(520)
            subtitleAlpha.animateTo(1f, tween(420))
        }
        delay(2050)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(380)) + scaleOut(targetScale = 1.06f, animationSpec = tween(380)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioObsidian)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                BotswanaSkyBlue.copy(alpha = 0.28f),
                                PgpBadgeYellow.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.44f),
                            radius = size.minDimension * 0.72f
                        )
                    )
                }
                .statusBarsPadding()
                .testTag("launch_animation_screen")
        ) {
            TextButton(
                onClick = onFinished,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 12.dp)
                    .height(48.dp)
                    .testTag("skip_launch_animation_button")
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFB7C7D6)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(210.dp)
                ) {
                    // Expanding radar rings + animated camera viewfinder corner brackets
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseRadius = size.minDimension * 0.30f

                        drawCircle(
                            color = BotswanaSkyBright.copy(alpha = ringFade),
                            radius = baseRadius * ringExpand,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = PgpBadgeYellow.copy(alpha = ringFade * 0.75f),
                            radius = baseRadius * (ringExpand * 0.85f),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )

                        // Animated camera viewfinder brackets
                        val spread = bracketInset.value.dp.toPx()
                        val boxLeft = center.x - 62.dp.toPx() - spread
                        val boxTop = center.y - 62.dp.toPx() - spread
                        val boxRight = center.x + 62.dp.toPx() + spread
                        val boxBottom = center.y + 62.dp.toPx() + spread
                        val arm = 22.dp.toPx()
                        val strokeW = 3.5.dp.toPx()
                        val bracketColor = PgpBadgeYellow.copy(alpha = badgeAlpha.value)

                        // Top-left
                        drawLine(bracketColor, Offset(boxLeft, boxTop), Offset(boxLeft + arm, boxTop), strokeW, StrokeCap.Round)
                        drawLine(bracketColor, Offset(boxLeft, boxTop), Offset(boxLeft, boxTop + arm), strokeW, StrokeCap.Round)
                        // Top-right
                        drawLine(bracketColor, Offset(boxRight, boxTop), Offset(boxRight - arm, boxTop), strokeW, StrokeCap.Round)
                        drawLine(bracketColor, Offset(boxRight, boxTop), Offset(boxRight, boxTop + arm), strokeW, StrokeCap.Round)
                        // Bottom-left
                        drawLine(bracketColor, Offset(boxLeft, boxBottom), Offset(boxLeft + arm, boxBottom), strokeW, StrokeCap.Round)
                        drawLine(bracketColor, Offset(boxLeft, boxBottom), Offset(boxLeft, boxBottom - arm), strokeW, StrokeCap.Round)
                        // Bottom-right
                        drawLine(bracketColor, Offset(boxRight, boxBottom), Offset(boxRight - arm, boxBottom), strokeW, StrokeCap.Round)
                        drawLine(bracketColor, Offset(boxRight, boxBottom), Offset(boxRight, boxBottom - arm), strokeW, StrokeCap.Round)
                    }

                    // Custom App Icon Emblem
                    Image(
                        painter = painterResource(id = R.drawable.pgp_launcher_foreground),
                        contentDescription = "PGP Social Emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(104.dp)
                            .scale(badgeScale.value)
                            .alpha(badgeAlpha.value)
                            .clip(RoundedCornerShape(26.dp))
                            .border(2.dp, BotswanaSkyBright.copy(alpha = 0.55f), RoundedCornerShape(26.dp))
                    )
                }

                Spacer(Modifier.height(18.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .alpha(titleAlpha.value)
                        .padding(top = titleOffset.value.dp)
                ) {
                    Text(
                        text = "PGP SOCIAL",
                        style = MaterialTheme.typography.displayLarge,
                        color = StudioOnSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = PgpBadgeYellow,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "BOTSWANA • CAMERA-ONLY • 16+",
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeInk,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.alpha(subtitleAlpha.value)
                ) {
                    Text(
                        text = "Dumela — Real Batswana. Zero Catfish.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB7C7D6),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
