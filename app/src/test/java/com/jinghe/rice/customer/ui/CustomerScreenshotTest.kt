package com.jinghe.rice.customer.ui

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.jinghe.rice.common.ui.JingheTheme
import org.junit.Rule
import org.junit.Test

class CustomerScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar",
    )

    @Test
    fun home() {
        paparazzi.snapshot {
            JingheTheme {
                CustomerHomeScreenshot()
            }
        }
    }
}
