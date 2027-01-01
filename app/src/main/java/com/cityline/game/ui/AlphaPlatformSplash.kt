package com.cityline.game.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.cityline.game.R
import kotlinx.coroutines.delay

private val AlphaCrimson = Color(0xFFCD1A2C)

/**
 * Full-screen ALPHA PLATFORM studio launch splash:
 * - 0.0s .. 1.0s: Pure solid crimson red (#CD1A2C), seamlessly matching Android windowBackground.
 * - 1.0s .. 2.85s: Crisp transparent white ALPHA PLATFORM logo eases in at center while the
 *   decontaminated dual-arc spinner rotates smoothly at the bottom.
 * - 2.85s .. 3.30s: Smooth fade-out revealing the live 3D Cityline world menu.
 */
@Composable
fun AlphaPlatformSplashOverlay(
    onFinished: () -> Unit
) {
    var logoVisible by remember { mutableStateOf(false) }
    var fadingOut by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(1000L)
        logoVisible = true
        delay(1850L)
        fadingOut = true
        delay(450L)
        onFinished()
    }

    val logoAlpha by animateFloatAsState(
        targetValue = if (logoVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "alphaLogoAlpha"
    )
    val logoScale by animateFloatAsState(
        targetValue = if (logoVisible) 1f else 0.92f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "alphaLogoScale"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (fadingOut) 0f else 1f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "splashOverlayAlpha"
    )

    val spinTransition = rememberInfiniteTransition(label = "splashLoaderSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 880, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "splashLoaderAngle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .background(AlphaCrimson)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        Image(
            painter = painterResource(id = R.drawable.splash_alpha_logo),
            contentDescription = "ALPHA PLATFORM",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.70f)
                .graphicsLayer {
                    alpha = logoAlpha
                    scaleX = logoScale
                    scaleY = logoScale
                }
        )

        Image(
            painter = painterResource(id = R.drawable.splash_loader_arcs),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 72.dp)
                .size(54.dp)
                .graphicsLayer {
                    alpha = logoAlpha
                    rotationZ = spinAngle
                }
        )
    }
}
