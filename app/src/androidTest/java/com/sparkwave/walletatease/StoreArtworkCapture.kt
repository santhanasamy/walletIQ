package com.sparkwave.walletatease

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Instrumented test suite for capturing Play Store artwork assets.
 */
@RunWith(AndroidJUnit4::class)
class StoreArtworkCapture {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Renders the adaptive launcher icon (background + foreground) to a 512×512 PNG
     * for the Play Store. The full-bleed square includes both layers; Play applies
     * its own mask.
     */
    @Test
    fun icon512() {
        val drawable = ResourcesCompat.getDrawable(
            context.resources,
            R.mipmap.ic_launcher,
            context.theme
        )
        requireNotNull(drawable) { "ic_launcher drawable not found" }
        require(drawable is AdaptiveIconDrawable) {
            "ic_launcher must be an AdaptiveIconDrawable (mipmap-anydpi/ic_launcher.xml), got ${drawable.javaClass.name}"
        }

        val adaptiveIcon = drawable
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        adaptiveIcon.background.setBounds(-128, -128, 640, 640)
        adaptiveIcon.background.draw(canvas)

        adaptiveIcon.foreground.setBounds(-128, -128, 640, 640)
        adaptiveIcon.foreground.draw(canvas)

        val dir = File(context.getExternalFilesDir(null), "walletatease_store")
        dir.mkdirs()
        val file = File(dir, "icon_512.png")

        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        assertTrue("icon_512.png should exist after writing", file.exists())

        val decoded = BitmapFactory.decodeFile(file.absolutePath)
        requireNotNull(decoded) { "Failed to decode icon_512.png" }
        assertEquals("Width should be 512", 512, decoded.width)
        assertEquals("Height should be 512", 512, decoded.height)

        assertEquals("Top-left corner should be opaque", 255, Color.alpha(decoded.getPixel(0, 0)))
        assertEquals("Top-right corner should be opaque", 255, Color.alpha(decoded.getPixel(511, 0)))
        assertEquals("Bottom-left corner should be opaque", 255, Color.alpha(decoded.getPixel(0, 511)))
        assertEquals("Bottom-right corner should be opaque", 255, Color.alpha(decoded.getPixel(511, 511)))
    }
}
