package com.jinghe.rice.customer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.jinghe.rice.common.ui.JingheTheme
import com.jinghe.rice.customer.ui.CustomerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent {
            JingheTheme {
                CustomerApp()
            }
        }
    }
}
