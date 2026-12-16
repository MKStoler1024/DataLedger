package com.dataledger.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 间距 token（8dp 基线：2/4/8/12/16/24/32），CompositionLocal 提供 */
@Immutable
data class AppSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    /** space900：给列表底部留出 FAB 高度，避免悬浮按钮压住最后一条内容 */
    val fabClearance: Dp = 72.dp,
)

val LocalSpacing = staticCompositionLocalOf { AppSpacing() }
