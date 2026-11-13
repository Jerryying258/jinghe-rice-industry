package com.jinghe.rice.server

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.io.path.deleteIfExists

class ImageStorage(private val config: AppConfig) {
    fun saveProductImage(bytes: ByteArray): String {
        if (bytes.size > 12 * 1024 * 1024) {
            throw BusinessException("IMAGE_TOO_LARGE", "图片不能超过 12 MB")
        }
        val source = ImageIO.read(bytes.inputStream())
            ?: throw BusinessException("INVALID_IMAGE", "无法读取图片")
        val resized = resizeToMobile(source)
        val encoded = encodeJpegUnderLimit(resized, 500 * 1024)
        val relative = "products/${UUID.randomUUID()}.jpg"
        val target = config.imageDir.resolve(relative)
        Files.createDirectories(target.parent)
        Files.write(target, encoded)
        return relative
    }

    fun savePaymentQr(bytes: ByteArray): String {
        if (bytes.size > 2 * 1024 * 1024) {
            throw BusinessException("IMAGE_TOO_LARGE", "收款码图片不能超过 2 MB")
        }
        val image = ImageIO.read(bytes.inputStream())
            ?: throw BusinessException("INVALID_IMAGE", "无法读取收款码图片")
        val relative = "payment/qr-${UUID.randomUUID()}.png"
        val target = config.imageDir.resolve(relative)
        Files.createDirectories(target.parent)
        if (!ImageIO.write(image, "png", target.toFile())) {
            throw BusinessException("INVALID_IMAGE", "收款码无法转换")
        }
        return relative
    }

    fun resolve(relativePath: String): Path {
        val root = config.imageDir.toAbsolutePath().normalize()
        val resolved = root.resolve(relativePath).normalize()
        if (!resolved.startsWith(root)) throw BusinessException("FORBIDDEN", "非法文件路径", io.ktor.http.HttpStatusCode.Forbidden)
        if (!Files.isRegularFile(resolved)) throw notFound("图片不存在")
        return resolved
    }

    fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        runCatching { config.imageDir.resolve(relativePath).normalize().deleteIfExists() }
    }

    private fun resizeToMobile(source: BufferedImage): BufferedImage {
        val maxEdge = 1280
        val scale = minOf(1.0, maxEdge.toDouble() / maxOf(source.width, source.height))
        if (scale >= 1.0) return source
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val target = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = target.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
        }
        return target
    }

    private fun encodeJpegUnderLimit(source: BufferedImage, limit: Int): ByteArray {
        val rgb = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        val graphics = rgb.createGraphics()
        graphics.drawImage(source, 0, 0, null)
        graphics.dispose()
        var quality = 0.84f
        var result: ByteArray
        do {
            result = encodeJpeg(rgb, quality)
            quality -= 0.1f
        } while (result.size > limit && quality >= 0.34f)
        return result
    }

    private fun encodeJpeg(image: BufferedImage, quality: Float): ByteArray {
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        val output = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(output).use { imageOutput ->
            writer.output = imageOutput
            val params = writer.defaultWriteParam
            if (params.canWriteCompressed()) {
                params.compressionMode = ImageWriteParam.MODE_EXPLICIT
                params.compressionQuality = quality
            }
            writer.write(null, IIOImage(image, null, null), params)
        }
        writer.dispose()
        return output.toByteArray()
    }
}
