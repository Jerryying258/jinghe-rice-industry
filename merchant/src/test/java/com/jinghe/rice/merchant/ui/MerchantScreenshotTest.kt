package com.jinghe.rice.merchant.ui

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.jinghe.rice.common.ui.JingheTheme
import org.junit.Rule
import org.junit.Test

class MerchantScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar",
    )

    @Test
    fun dashboard() {
        paparazzi.snapshot {
            JingheTheme {
                MerchantDashboardScreenshot()
            }
        }
    }
}
