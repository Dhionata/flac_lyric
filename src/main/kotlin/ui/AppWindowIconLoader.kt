package ui

import java.awt.Image
import java.awt.Window
import javax.imageio.ImageIO

object AppWindowIconLoader {
    private val ICON_PATHS = listOf(
        "/icons/app-16.png",
        "/icons/app-32.png",
        "/icons/app-64.png",
        "/icons/app-128.png",
        "/icons/app-256.png",
    )

    private val cachedIcons: List<Image> by lazy {
        ICON_PATHS.mapNotNull { path ->
            AppWindowIconLoader::class.java.getResourceAsStream(path)?.use { stream ->
                runCatching { ImageIO.read(stream) }.getOrNull()
            }
        }
    }

    private val cachedFaviconIco: ByteArray? by lazy {
        AppWindowIconLoader::class.java.getResourceAsStream("/icons/app.ico")?.use { it.readBytes() }
    }

    private val cachedFaviconSvg: ByteArray? by lazy {
        AppWindowIconLoader::class.java.getResourceAsStream("/icons/app.svg")?.use { it.readBytes() }
    }

    fun loadIcons(): List<Image> = cachedIcons

    fun loadFaviconIcoBytes(): ByteArray? = cachedFaviconIco

    fun loadFaviconSvgBytes(): ByteArray? = cachedFaviconSvg

    fun applyTo(window: Window) {
        val icons = loadIcons()
        if (icons.isNotEmpty()) {
            window.iconImages = icons
        }
    }
}
