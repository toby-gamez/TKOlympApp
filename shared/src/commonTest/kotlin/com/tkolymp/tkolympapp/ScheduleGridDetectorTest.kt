package com.tkolymp.tkolympapp

import com.tkolymp.shared.campschedule.CellRect
import com.tkolymp.shared.campschedule.ScheduleEntry
import com.tkolymp.shared.campschedule.ScheduleGridDetector
import com.tkolymp.shared.campschedule.scheduleDayFromCells
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ScheduleGridDetectorTest {

    /** White canvas with black rectangles drawn on it, as 8-bit luminance. */
    private class Canvas(val width: Int, val height: Int) {
        val px = ByteArray(width * height) { 0xF0.toByte() }
        fun fill(left: Int, top: Int, right: Int, bottom: Int, value: Int = 0x10) {
            for (y in top until bottom) for (x in left until right) px[y * width + x] = value.toByte()
        }
        fun hLine(y: Int, x0: Int = 0, x1: Int = width) = fill(x0, y - 1, x1, y + 2)
        fun vLine(x: Int, y0: Int, y1: Int) = fill(x - 1, y0, x + 2, y1)
    }

    private val width = 600
    private val height = 420
    private val cols = listOf(3, 110, 270, 430, 596)
    // title bar (merged), header, lesson, note (merged), lesson
    private val rows = listOf(3, 60, 120, 180, 240, 300)
    private val mergedRows = setOf(0, 3)

    private fun table(): Canvas {
        val c = Canvas(width, height)
        rows.forEach { c.hLine(it) }
        for (r in 0 until rows.size - 1) {
            val (top, bottom) = rows[r] to rows[r + 1]
            if (r in mergedRows) {
                // Only the outer borders and the time-column divider run through a merged row.
                listOf(cols.first(), cols[1], cols.last()).forEach { c.vLine(it, top, bottom) }
            } else {
                cols.forEach { c.vLine(it, top, bottom) }
            }
        }
        // "Text" as on a real schedule: a title, a name per header cell, a time per row, some lessons,
        // and a note in the middle of the merged row.
        c.fill(260, 25, 340, 35)
        for (i in 1 until cols.size - 1) c.fill(cols[i] + 30, 85, cols[i] + 90, 95)
        for (r in 2 until rows.size - 1) c.fill(30, rows[r] + 25, 80, rows[r] + 35)
        c.fill(130, 140, 200, 150)
        c.fill(300, 260, 380, 270)
        c.fill(250, 205, 330, 215)
        return c
    }

    private fun near(expected: Int, actual: Int) = abs(expected - actual) <= 3

    @Test
    fun `finds rows and columns of a table`() {
        val c = table()
        val grid = ScheduleGridDetector.detectGrid(c.px, c.width, c.height)

        // The last ruled line is at y=300; the blank page below it becomes one trailing row.
        assertEquals(rows.size, grid.size)
        listOf(1, 2, 4).forEach { r ->
            val row = grid[r]
            assertEquals(cols.size - 1, row.size, "row $r cells")
            row.forEachIndexed { i, cell ->
                assertTrue(near(cols[i], cell.left) && near(cols[i + 1], cell.right), "row $r col $i: $cell")
                assertTrue(near(rows[r], cell.top) && near(rows[r + 1], cell.bottom), "row $r col $i: $cell")
            }
        }
    }

    @Test
    fun `merged rows come back as time cell plus one cell tightened to the ink`() {
        val c = table()
        val grid = ScheduleGridDetector.detectGrid(c.px, c.width, c.height)

        assertEquals(2, grid[0].size, "title bar")
        val note: CellRect = grid[3][1]
        assertEquals(2, grid[3].size, "note row")
        // Ink spans x 250..329; the crop keeps a 10 px margin either side.
        assertTrue(note.left in 236..242 && note.right in 336..342, "note crop $note")
        assertTrue(near(cols[0], grid[3][0].left) && near(cols[1], grid[3][0].right))
    }

    @Test
    fun `skew of tilted lines is measured in both directions`() {
        for (deg in listOf(1.0, -1.5)) {
            val c = Canvas(800, 500)
            val t = kotlin.math.tan(deg * kotlin.math.PI / 180)
            for (y0 in listOf(60, 140, 220, 300, 380)) {
                for (x in 40 until 760) {
                    val y = (y0 + x * t).toInt()
                    c.fill(x, y - 1, x + 1, y + 2)
                }
            }
            val skew = ScheduleGridDetector.estimateSkewDegrees(c.px, c.width, c.height)
            assertTrue(abs(skew - deg) <= 0.1, "expected $deg, got $skew")
        }
        assertTrue(abs(ScheduleGridDetector.estimateSkewDegrees(table().px, width, height)) <= 0.05)
    }

    @Test
    fun `table bounds skip a desk edge and paper margin but stop at the table border`() {
        // Table drawn 100 px in on a sheet that sits on a dark desk 40 px from the image edge.
        val off = 140
        val c = Canvas(width + 2 * off, height + 2 * off)
        c.fill(0, 0, c.width, c.height, 0x50)
        c.fill(40, 40, c.width - 40, c.height - 40, 0xF0)
        val t = table()
        for (y in 0 until height) for (x in 0 until width) {
            val v = t.px[y * width + x]
            if ((v.toInt() and 0xFF) < 0x80) c.px[(y + off) * c.width + x + off] = v
        }
        val b = ScheduleGridDetector.tableBounds(c.px, c.width, c.height)
        assertTrue(near(off + cols.first(), b.left + 3) && near(off + cols.last(), b.right - 4), "x $b")
        assertTrue(near(off + rows.first(), b.top + 3) && near(off + rows.last(), b.bottom - 4), "y $b")
    }

    @Test
    fun `table bounds keep text outside the outermost line of a borderless table`() {
        val c = table()
        // A first column of text left of the first ruled line: it must not be cut off.
        val shifted = Canvas(width + 120, height)
        for (y in 0 until height) for (x in 0 until width) shifted.px[y * shifted.width + x + 120] = c.px[y * width + x]
        shifted.fill(30, 140, 90, 150)
        shifted.fill(30, 260, 90, 270)
        val b = ScheduleGridDetector.tableBounds(shifted.px, shifted.width, shifted.height)
        assertEquals(0, b.left)
    }

    @Test
    fun `blank image has no grid`() {
        val c = Canvas(200, 200)
        assertEquals(emptyList(), ScheduleGridDetector.detectGrid(c.px, c.width, c.height))
    }

    @Test
    fun `schedule day skips the title bar and uses the first full row as header`() {
        val cells = listOf(
            listOf(null, "PONDĚLÍ"),
            listOf("", "Filip", "Jana", "Hojdy"),
            listOf("9:00", "LAT 1", null, "STT 2"),
            listOf("12:00", "Oběd"),
        )
        val day = scheduleDayFromCells("PONDĚLÍ", cells)
        assertEquals(listOf("Filip", "Jana", "Hojdy"), day.columns)
        assertEquals(2, day.schedule.size)
        assertIs<ScheduleEntry.Note>(day.schedule[1])
    }
}
