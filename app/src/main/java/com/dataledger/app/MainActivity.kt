package com.dataledger.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dataledger.app.data.ThemeMode
import com.dataledger.app.ui.LedgerApp
import com.dataledger.app.ui.LedgerViewModel
import com.dataledger.app.ui.theme.DataLedgerTheme
import com.dataledger.app.util.DiagLog

class MainActivity : ComponentActivity() {
    private val vm: LedgerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DiagLog.init(applicationContext)
        DiagLog.installCrashHandler()
        setContent {
            val uiConfig by vm.uiConfig.collectAsStateWithLifecycle()
            val darkTheme = when (uiConfig.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 手动切换亮暗色时，系统栏图标明暗也要跟着应用主题（而不是只跟随系统）
            val view = LocalView.current
            SideEffect {
                if (!view.isInEditMode) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                        navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    )
                }
            }
            DataLedgerTheme(darkTheme = darkTheme, dynamicColor = uiConfig.dynamicColor) {
                LedgerApp(vm)
            }
        }
    }
}
