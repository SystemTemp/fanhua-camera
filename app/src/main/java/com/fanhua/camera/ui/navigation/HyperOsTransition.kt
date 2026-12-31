package com.fanhua.camera.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 澎湃 OS（HyperOS）风格页面切换。
 *
 * 前进入场：新页面从右侧整页滑入（阻尼弹簧，略微过冲），同时由 0.92 放大到 1；
 * 旧页面只向左退 1/4 屏、缩到 0.92 并淡出 —— 「推页 + 视差 + 缩退」的层次感；
 * 返回时方向相反（新页面从左侧滑入，旧页面向右退）。
 *
 * @param direction 返回正数表示前进（新页从右进），负数表示返回（新页从左进）。
 */
@Composable
fun <S> HyperOsPageTransition(
    targetState: S,
    modifier: Modifier = Modifier,
    direction: (initial: S, target: S) -> Int = { _, _ -> 1 },
    content: @Composable (S) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            val forward = direction(initialState, targetState) >= 0
            val enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                initialOffsetX = { fullWidth -> if (forward) fullWidth else -fullWidth }
            ) +
                fadeIn(animationSpec = tween(durationMillis = 260, delayMillis = 40)) +
                scaleIn(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    initialScale = 0.92f
                )
            val exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 }
            ) +
                fadeOut(animationSpec = tween(durationMillis = 300)) +
                scaleOut(
                    animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                    targetScale = 0.92f
                )
            (enter togetherWith exit) using SizeTransform(clip = false)
        },
        label = "hyperOsPageTransition"
    ) { state ->
        content(state)
    }
}
