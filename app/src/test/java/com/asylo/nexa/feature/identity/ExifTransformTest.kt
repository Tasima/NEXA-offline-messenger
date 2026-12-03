package com.asylo.nexa.feature.identity

import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExifTransformTest {

    @Test
    fun upright_or_unknown_orientations_need_no_transform() {
        assertNull(exifTransform(ExifInterface.ORIENTATION_NORMAL))
        assertNull(exifTransform(ExifInterface.ORIENTATION_UNDEFINED))
        assertNull(exifTransform(9))
        assertNull(exifTransform(-1))
    }

    @Test
    fun each_orientation_maps_to_its_rotation_and_mirror() {
        assertEquals(ExifTransform(0, mirror = true), exifTransform(ExifInterface.ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(ExifTransform(180), exifTransform(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(ExifTransform(180, mirror = true), exifTransform(ExifInterface.ORIENTATION_FLIP_VERTICAL))
        assertEquals(ExifTransform(90, mirror = true), exifTransform(ExifInterface.ORIENTATION_TRANSPOSE))
        assertEquals(ExifTransform(90), exifTransform(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(ExifTransform(270, mirror = true), exifTransform(ExifInterface.ORIENTATION_TRANSVERSE))
        assertEquals(ExifTransform(270), exifTransform(ExifInterface.ORIENTATION_ROTATE_270))
    }

    /**
     * Checks the transforms against the EXIF definition: the tag names the visual side where the
     * stored image's first row and first column end up. A 3x2 image shows where its top-left and
     * top-right pixels land.
     */
    @Test
    fun transforms_put_the_first_row_and_column_where_exif_says() {
        val w = 3
        val h = 2
        // Orientation to (where stored (0,0) lands, where stored (w-1,0) lands) in the upright frame.
        val expected = mapOf(
            ExifInterface.ORIENTATION_NORMAL to ((0 to 0) to (w - 1 to 0)),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to ((w - 1 to 0) to (0 to 0)),
            ExifInterface.ORIENTATION_ROTATE_180 to ((w - 1 to h - 1) to (0 to h - 1)),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to ((0 to h - 1) to (w - 1 to h - 1)),
            // Turned a quarter: the upright frame is h wide and w tall.
            ExifInterface.ORIENTATION_TRANSPOSE to ((0 to 0) to (0 to w - 1)),
            ExifInterface.ORIENTATION_ROTATE_90 to ((h - 1 to 0) to (h - 1 to w - 1)),
            ExifInterface.ORIENTATION_TRANSVERSE to ((h - 1 to w - 1) to (h - 1 to 0)),
            ExifInterface.ORIENTATION_ROTATE_270 to ((0 to w - 1) to (0 to 0)),
        )
        expected.forEach { (orientation, corners) ->
            val transform = exifTransform(orientation) ?: ExifTransform(0)
            val actual = place(transform, w, h, 0, 0) to place(transform, w, h, w - 1, 0)
            assertEquals("orientation $orientation", corners, actual)
        }
    }

    /** Where stored pixel ([x], [y]) of a [w]x[h] image lands: rotate clockwise, then mirror. */
    private fun place(t: ExifTransform, w: Int, h: Int, x: Int, y: Int): Pair<Int, Int> {
        var px = x
        var py = y
        var height = h
        var width = w
        repeat(t.degrees / 90) {
            val turnedX = height - 1 - py
            py = px
            px = turnedX
            height = width.also { width = height }
        }
        if (t.mirror) px = width - 1 - px
        return px to py
    }
}
