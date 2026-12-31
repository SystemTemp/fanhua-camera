package com.fanhua.camera.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset

/**
 * 动效规范：全应用的弹簧 / 时长 / 进出场统一收口到这里。
 *
 * - 按压反馈：SnappySpring（快、稳、不拖泥带水）
 * - 选中 / 强调：BouncySpring（带一点回弹的 Q 感）
 * - 面板进出场：ControlsEnter / ControlsExit（自下而上滑入 + 淡入，克制）
 */
object FanhuaMotion {

    val SnappySpring = spring<Float>(dampingRatio = 0.7f, stiffness = 720f)
    val BouncySpring = spring<Float>(dampingRatio = 0.55f, stiffness = 520f)
    val GentleSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 320f)

    val SnappyIntSpring = spring<IntOffset>(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMediumLow
    )

    const val FastMs = 160
    const val MediumMs = 240
    const val SlowMs = 360

    val ControlsEnter: EnterTransition =
        slideInVertically(animationSpec = SnappyIntSpring, initialOffsetY = { it / 5 }) +
            fadeIn(animationSpec = tween(MediumMs, easing = FastOutSlowInEasing))

    val ControlsExit: ExitTransition =
        slideOutVertically(
            animationSpec = tween(FastMs, easing = FastOutLinearInEasing),
            targetOffsetY = { it / 6 }
        ) + fadeOut(animationSpec = tween(140))

    val TopBarEnter: EnterTransition =
        slideInVertically(animationSpec = SnappyIntSpring, initialOffsetY = { -it / 5 }) +
            fadeIn(animationSpec = tween(MediumMs, easing = FastOutSlowInEasing))

    val TopBarExit: ExitTransition =
        slideOutVertically(
            animationSpec = tween(FastMs, easing = FastOutLinearInEasing),
            targetOffsetY = { -it / 6 }
        ) + fadeOut(animationSpec = tween(140))
}
