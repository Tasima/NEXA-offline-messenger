package com.asylo.nexa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every launcher icon shows the NEXA mark of the splash screen (ic_splash_mark): the adaptive
 * foreground in its colours, the themed monochrome layer in one colour, both on nexa_black, and
 * the legacy PNGs for Android 7.x likewise. Reads the resource files, like ManifestContractTest.
 */
class LauncherIconTest {

    private val android = "http://schemas.android.com/apk/res/android"

    private fun file(relative: String) =
        listOf(File(relative), File("app/$relative")).first { it.isFile }

    private fun parse(relative: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(file(relative)).documentElement

    private fun Element.children(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun Element.attrs(vararg names: String): List<String> =
        names.map { getAttributeNS(android, it).replace(Regex("\\s+"), " ") }

    /** The mark's shape: the group transform and every path with its stroke. */
    private fun geometry(drawable: String): List<List<String>> {
        val vector = parse("src/main/res/drawable/$drawable.xml")
        val group = vector.children("group").single().attrs("scaleX", "scaleY", "translateX", "translateY")
        return listOf(group) + vector.children("path").map {
            it.attrs("pathData", "strokeWidth", "strokeLineCap", "strokeLineJoin")
        }
    }

    private fun colours(drawable: String): List<List<String>> =
        parse("src/main/res/drawable/$drawable.xml").children("path").map { it.attrs("strokeColor", "fillColor") }

    @Test
    fun the_adaptive_foreground_is_the_splash_mark_in_its_colours() {
        assertEquals(geometry("ic_splash_mark"), geometry("ic_launcher_foreground"))
        assertEquals(colours("ic_splash_mark"), colours("ic_launcher_foreground"))
    }

    @Test
    fun the_themed_icon_draws_the_same_mark() {
        assertEquals(geometry("ic_splash_mark"), geometry("ic_launcher_monochrome"))
    }

    @Test
    fun the_adaptive_background_is_nexa_black() {
        val solid = parse("src/main/res/drawable/ic_launcher_background.xml").children("solid").single()
        assertEquals("@color/nexa_black", solid.getAttributeNS(android, "color"))
    }

    @Test
    fun the_legacy_icons_are_the_mark_on_nexa_black() {
        val densities = listOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
        for ((density, size) in densities) {
            for (name in listOf("ic_launcher", "ic_launcher_round")) {
                val label = "$density/$name"
                val image = ImageIO.read(file("src/main/res/mipmap-$density/$name.png"))
                assertEquals(label, size, image.width)
                assertEquals(label, size, image.height)
                // Left of the N, inside the hexagon: the background.
                assertEquals(label, NEXA_BLACK, image.getRGB(size * 3 / 10, size / 2))
                // The middle of the N's diagonal: the accent.
                val centre = image.getRGB(size / 2, size / 2)
                val red = centre shr 16 and 0xFF
                val blue = centre and 0xFF
                assertTrue("$label centre is the cyan accent", blue > 150 && red < 60)
            }
        }
    }

    private companion object {
        /** colors.xml nexa_black, opaque. */
        const val NEXA_BLACK = 0xFF0A0A0C.toInt()
    }
}
