@file:OptIn(kotlin.io.path.ExperimentalPathApi::class)

package com.jinghe.rice.server

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ImageStorageTest {
    @Test
    fun `product images are resized below mobile budget and qr is normalized to png`() {
        val config = AppConfig(
            dataDir = Files.createTempDirectory("jinghe-image-test-"),
            port = 0,
            seedDemoData = false,
        )
        config.prepare()
        try {
            val storage = ImageStorage(config)
            val noise = BufferedImage(2400, 1800, BufferedImage.TYPE_INT_RGB)
            for (x in 0 until noise.width) {
                for (y in 0 until noise.height) {
                    noise.setRGB(x, y, Color((x * 7 + y * 13) % 255, (x * 17) % 255, (y * 11) % 255).rgb)
                }
            }
            val productBytes = encode(noise, "png")
            val productPath = storage.saveProductImage(productBytes)
            val productFile = storage.resolve(productPath)
            assertTrue(Files.size(productFile) <= 500 * 1024)
            assertNotNull(ImageIO.read(productFile.toFile()))

            val qr = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB)
            val graphics = qr.createGraphics()
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, 600, 600)
            graphics.color = Color.BLACK
            graphics.fillRect(70, 70, 180, 180)
            graphics.dispose()
            val qrPath = storage.savePaymentQr(encode(qr, "jpg"))
            assertTrue(qrPath.endsWith(".png"))
            assertNotNull(ImageIO.read(storage.resolve(qrPath).toFile()))
        } finally {
            config.dataDir.deleteRecursively()
        }
    }

    private fun encode(image: BufferedImage, format: String): ByteArray {
        val output = ByteArrayOutputStream()
        ImageIO.write(image, format, output)
        return output.toByteArray()
    }
}
