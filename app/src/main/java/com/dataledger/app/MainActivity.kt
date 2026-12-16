package com.dataledger.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.dataledger.app.ui.LedgerApp
import com.dataledger.app.ui.LedgerViewModel
import com.dataledger.app.ui.theme.DataLedgerTheme

class MainActivity : ComponentActivity() {
    private val vm: LedgerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DataLedgerTheme {
                LedgerApp(vm)
            }
        }
    }
}
