package com.jinghe.rice.merchant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.jinghe.rice.common.ui.JingheTheme
import com.jinghe.rice.merchant.ui.MerchantApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent {
            JingheTheme {
                MerchantApp()
            }
        }
    }
}
