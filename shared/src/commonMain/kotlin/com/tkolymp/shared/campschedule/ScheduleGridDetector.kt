package com.tkolymp.shared.campschedule

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tan

/** A cell's bounding box in image pixels; [right] and [bottom] are exclusive. */
data class CellRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Pure-Kotlin port of the Android OpenCV `GridDetector` (composeApp androidMain campschedule), used
 * where OpenCV isn't available (iOS). Same algorithm and constants: adaptive mean threshold, then
 * row/column projection profiles whose peaks are the table's grid lines. See the Android file for the
 * reasoning behind each constant; keep the two in step.
 *
 * A merged/full-width row (a title bar like "PONDĚLÍ" or a note like "Oběd") has no internal column
 * dividers and comes back with 2 cells: the time cell and one cell tightened to the row's ink. The
 * header row is therefore not necessarily row 0 (see [scheduleDayFromCells]).
 */
object ScheduleGridDetector {

    private const val ADAPTIVE_BLOCK_SIZE = 15
    private const val ADAPTIVE_C = 8
    private const val PEAK_THRESHOLD_FRACTION = 0.5
    private const val MIN_PEAK_GAP_FRACTION = 0.02
    private const val MIN_PEAK_GAP_FLOOR_PX = 5
    private const val EDGE_MARGIN_FRACTION = 0.01
    private const val EDGE_MARGIN_FLOOR_PX = 5
    private const val ROW_INTERNAL_THRESHOLD_FRACTION = 0.85
    private const val ROW_INTERNAL_WINDOW_COLUMN_FRACTION = 0.06
    private const val ROW_INTERNAL_WINDOW_FLOOR_PX = 3
    private const val MIN_SEGMENT_HEIGHT_PX = 8
    private const val MERGED_TEXT_MARGIN_PX = 10
    private const val MERGED_INK_THRESHOLD_FRACTION = 0.15
    private const val MERGED_BORDER_EXCLUSION_PX = 4

    /**
     * [gray] holds [width]×[height] 8-bit luminance values, row-major, top row first
     * (read each byte as unsigned). Returns the cells row by row, or an empty list when no grid is found.
     */
    fun detectGrid(gray: ByteArray, width: Int, height: Int): List<List<CellRect>> {
        require(gray.size >= width * height) { "gray buffer too small" }
        if (width <= 0 || height <= 0) return emptyList()
        val binary = Binary(adaptiveThresholdInv(gray, width, height), width, height)

        val rowMinPeakGap = (height * MIN_PEAK_GAP_FRACTION).toInt().coerceAtLeast(MIN_PEAK_GAP_FLOOR_PX)
        val colMinPeakGap = (width * MIN_PEAK_GAP_FRACTION).toInt().coerceAtLeast(MIN_PEAK_GAP_FLOOR_PX)
        val rowEdgeMargin = (height * EDGE_MARGIN_FRACTION).toInt().coerceAtLeast(EDGE_MARGIN_FLOOR_PX)
        val colEdgeMargin = (width * EDGE_MARGIN_FRACTION).toInt().coerceAtLeast(EDGE_MARGIN_FLOOR_PX)

        val rowBoundaries = dropThinSegments(
            addEdges(findPeaks(binary.rowSums(), PEAK_THRESHOLD_FRACTION, rowMinPeakGap), height, rowEdgeMargin)
        )
        val colBoundaries = dropThinSegments(
            addEdges(findPeaks(binary.colSums(0, height), PEAK_THRESHOLD_FRACTION, colMinPeakGap), width, colEdgeMargin)
        )
        if (rowBoundaries.size < 2 || colBoundaries.size < 2) return emptyList()

        val internalCols = colBoundaries.drop(2).dropLast(1)
        val avgColumnWidth = (colBoundaries.last() - colBoundaries.first()) / (colBoundaries.size - 1)
        val dividerWindow = (avgColumnWidth * ROW_INTERNAL_WINDOW_COLUMN_FRACTION).toInt()
            .coerceAtLeast(ROW_INTERNAL_WINDOW_FLOOR_PX)

        return (0 until rowBoundaries.size - 1).map { row ->
            val rowTop = rowBoundaries[row]
            val rowBottom = rowBoundaries[row + 1]
            if (!hasInternalColumnDividers(binary, internalCols, rowTop, rowBottom, dividerWindow)) {
                listOf(
                    CellRect(colBoundaries[0], rowTop, colBoundaries[1], rowBottom),
                    tightenMergedCellRect(binary, rowTop, rowBottom, colBoundaries[1], colBoundaries.last())
                )
            } else {
                (0 until colBoundaries.size - 1).map { col ->
                    CellRect(colBoundaries[col], rowTop, colBoundaries[col + 1], rowBottom)
                }
            }
        }
    }

    // ---- Pre-steps for handheld photos (not part of the Android OpenCV detector) ----------------
    //
    // detectGrid's projection profiles need the grid lines to be axis-aligned to within a few px across
    // the whole table (at 0.3° a 2000 px wide line already drifts 10 px and rows start to split), and the
    // table to fill the image (a blank margin left of the table becomes an extra leading "column", which
    // shifts which dividers count as internal and breaks merged-row detection). A phone photo usually has
    // both a slight tilt and some margin, so callers straighten with [estimateSkewDegrees] and crop to
    // [tableBounds] first.

    private const val SKEW_MAX_DEGREES = 4.0
    private const val SKEW_COARSE_STEP = 0.1
    private const val SKEW_FINE_STEP = 0.02
    private const val SKEW_WORK_EDGE_PX = 1000
    // A strip beside the outermost line counts as blank margin when no pixel column (row) in it has
    // more than this fraction of the image height (width) as ink; a column of table text is far above.
    private const val BLANK_STRIP_INK_FRACTION = 0.01
    private const val TABLE_BOUNDS_PAD_PX = 3

    /**
     * Tilt of the table's horizontal lines, in degrees: positive when they fall to the right (image y
     * grows downwards). Rotating the image by minus this value straightens it. Found as the angle whose
     * row profile is sharpest (sum of squared bin counts), on a ~1000 px copy of the image.
     */
    fun estimateSkewDegrees(gray: ByteArray, width: Int, height: Int): Double {
        if (width <= 0 || height <= 0) return 0.0
        val f = ((max(width, height) + SKEW_WORK_EDGE_PX - 1) / SKEW_WORK_EDGE_PX).coerceAtLeast(1)
        val w = width / f
        val h = height / f
        if (w < 16 || h < 16) return 0.0
        val small = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            for (dy in 0 until f) for (dx in 0 until f) s += gray[(y * f + dy) * width + x * f + dx].toInt() and 0xFF
            small[y * w + x] = (s / (f * f)).toByte()
        }
        val on = adaptiveThresholdInv(small, w, h)
        val xs = IntArray(on.count { it })
        val ys = IntArray(xs.size)
        var n = 0
        for (i in on.indices) if (on[i]) { xs[n] = i % w; ys[n] = i / w; n++ }
        if (n == 0) return 0.0

        val margin = (w * tan(SKEW_MAX_DEGREES * PI / 180)).toInt() + 2
        val bins = IntArray(h + 2 * margin)
        fun score(deg: Double): Double {
            bins.fill(0)
            val t = tan(deg * PI / 180)
            for (i in 0 until n) {
                val b = (ys[i] - xs[i] * t).roundToInt() + margin
                if (b in bins.indices) bins[b]++
            }
            var s = 0.0
            for (c in bins) s += c.toDouble() * c
            return s
        }
        fun best(from: Double, to: Double, step: Double): Double {
            var bestDeg = 0.0
            var bestScore = -1.0
            var d = from
            while (d <= to + 1e-9) {
                val s = score(d)
                if (s > bestScore) { bestScore = s; bestDeg = d }
                d += step
            }
            return bestDeg
        }
        val coarse = best(-SKEW_MAX_DEGREES, SKEW_MAX_DEGREES, SKEW_COARSE_STEP)
        return best(coarse - SKEW_COARSE_STEP, coarse + SKEW_COARSE_STEP, SKEW_FINE_STEP)
    }

    /**
     * The table's box in a (straightened) image: each side moves inward past outer grid lines that
     * have only blank space beside them (desk edge, paper edge, page margin) and stops at the first
     * line with ink outside it, i.e. the table border. Without such lines the side stays at the image
     * edge, as detectGrid expects for a borderless table. A few px of margin are kept outside the border.
     * [ignoreEdgePx] is the band along the image edges that straightening filled in (its corner wedges
     * leave faint diagonal edges there), which doesn't count against a strip being blank.
     */
    fun tableBounds(gray: ByteArray, width: Int, height: Int, ignoreEdgePx: Int = 0): CellRect {
        val binary = Binary(adaptiveThresholdInv(gray, width, height), width, height)
        val colGap = (width * MIN_PEAK_GAP_FRACTION).toInt().coerceAtLeast(MIN_PEAK_GAP_FLOOR_PX)
        val rowGap = (height * MIN_PEAK_GAP_FRACTION).toInt().coerceAtLeast(MIN_PEAK_GAP_FLOOR_PX)
        var left = 0; var right = width; var top = 0; var bottom = height
        // Columns, then rows within those columns, and again, until nothing moves. Each pass looks inside
        // the last cut: a long outer edge (a sheet on a desk) outweighs a smaller table's lines, so the
        // table's lines only count as lines once that edge is outside the area.
        // A side cut at a line starts with that line's band, which must not count as ink in the other
        // axis's profile either.
        fun band(gap: Int) = TABLE_BOUNDS_PAD_PX + (gap / 2).coerceAtLeast(2)
        for (pass in 0 until 6) {
            val before = CellRect(left, top, right, bottom)
            val rowFrom = if (top > 0) (top + band(rowGap)).coerceAtMost(bottom) else top
            val rowTo = if (bottom < height) (bottom - band(rowGap)).coerceAtLeast(rowFrom) else bottom
            val (l, r) = trimToBorder(
                binary.colSums(rowFrom, rowTo, left, right), rowTo - rowFrom, colGap,
                ignoreStart = ignoreEdgePx - left, ignoreEnd = ignoreEdgePx - (width - right),
                cutStart = left > 0, cutEnd = right < width,
            )
            right = left + r; left += l
            val colFrom = if (left > 0) (left + band(colGap)).coerceAtMost(right) else left
            val colTo = if (right < width) (right - band(colGap)).coerceAtLeast(colFrom) else right
            val (t, b) = trimToBorder(
                binary.rowSums(colFrom, colTo, top, bottom), colTo - colFrom, rowGap,
                ignoreStart = ignoreEdgePx - top, ignoreEnd = ignoreEdgePx - (height - bottom),
                cutStart = top > 0, cutEnd = bottom < height,
            )
            bottom = top + b; top += t
            if (CellRect(left, top, right, bottom) == before) break
        }
        return CellRect(left, top, right, bottom)
    }

    /**
     * New [start, end) within [profile]. An outer line is skipped while the strip between it and the next
     * line inward is blank: a desk or paper edge has nothing but margin after it, the table border has a
     * column (row) of text. When the side's first remaining line has text outside it (a borderless table),
     * that side keeps the image edge.
     */
    private fun trimToBorder(
        rawProfile: IntArray,
        crossExtent: Int,
        minGap: Int,
        ignoreStart: Int,
        ignoreEnd: Int,
        cutStart: Boolean,
        cutEnd: Boolean,
    ): Pair<Int, Int> {
        // Keeps a line's own (possibly thick or slightly tilted) band out of the strips beside it.
        val guard = (minGap / 2).coerceAtLeast(2)
        // A side already cut at a line starts with that line's band: leave it out, so the lines inside count.
        val band = TABLE_BOUNDS_PAD_PX + guard
        val profile = rawProfile.copyOf()
        if (cutStart) for (i in 0 until minOf(band, profile.size)) profile[i] = 0
        if (cutEnd) for (i in maxOf(0, profile.size - band) until profile.size) profile[i] = 0
        val peaks = findPeaks(profile, PEAK_THRESHOLD_FRACTION, minGap)
        if (peaks.size < 2) return 0 to profile.size
        val blankMax = (crossExtent * BLANK_STRIP_INK_FRACTION).coerceAtLeast(3.0)
        fun blank(from: Int, to: Int): Boolean {
            val a = maxOf(from, ignoreStart, 0)
            val b = minOf(to, profile.size - ignoreEnd.coerceAtLeast(0))
            for (i in a until b) if (profile[i] > blankMax) return false
            return true
        }

        var first = 0
        while (first < peaks.size - 2 && blank(peaks[first] + guard, peaks[first + 1] - guard)) first++
        var last = peaks.size - 1
        while (last > first + 1 && blank(peaks[last - 1] + guard, peaks[last] - guard)) last--

        val start = if (first > 0 || blank(0, peaks[first] - guard)) (peaks[first] - TABLE_BOUNDS_PAD_PX).coerceAtLeast(0) else 0
        val end = if (last < peaks.size - 1 || blank(peaks[last] + guard, profile.size)) {
            (peaks[last] + TABLE_BOUNDS_PAD_PX + 1).coerceAtMost(profile.size)
        } else profile.size
        return start to end
    }

    /**
     * OpenCV `adaptiveThreshold(ADAPTIVE_THRESH_MEAN_C, THRESH_BINARY_INV, 15, 8)`: a pixel is "on" (ink)
     * when it is at least [ADAPTIVE_C] darker than the mean of its 15×15 neighbourhood, borders replicated.
     * The box sums run as a sliding window, so memory stays at one row of column sums.
     */
    private fun adaptiveThresholdInv(gray: ByteArray, width: Int, height: Int): BooleanArray {
        val r = ADAPTIVE_BLOCK_SIZE / 2
        val area = ADAPTIVE_BLOCK_SIZE * ADAPTIVE_BLOCK_SIZE
        val out = BooleanArray(width * height)
        fun px(x: Int, y: Int) = gray[y * width + x].toInt() and 0xFF

        // colAcc[x] = sum of the vertical window (rows y-r..y+r, clamped) in column x.
        val colAcc = IntArray(width)
        for (x in 0 until width) {
            var s = 0
            for (dy in -r..r) s += px(x, (dy).coerceIn(0, height - 1))
            colAcc[x] = s
        }
        for (y in 0 until height) {
            var s = 0
            for (dx in -r..r) s += colAcc[dx.coerceIn(0, width - 1)]
            val rowBase = y * width
            for (x in 0 until width) {
                // Rounded mean, as OpenCV's 8-bit box filter.
                val mean = (s + area / 2) / area
                out[rowBase + x] = px(x, y) - mean <= -ADAPTIVE_C
                s += colAcc[(x + r + 1).coerceAtMost(width - 1)] - colAcc[(x - r).coerceAtLeast(0)]
            }
            if (y + 1 < height) {
                val add = (y + r + 1).coerceAtMost(height - 1)
                val remove = (y - r).coerceAtLeast(0)
                for (x in 0 until width) colAcc[x] += px(x, add) - px(x, remove)
            }
        }
        return out
    }

    private class Binary(val on: BooleanArray, val width: Int, val height: Int) {
        /** "On" pixels per row within columns [left, right) and rows [top, bottom): horizontal line strength. */
        fun rowSums(left: Int = 0, right: Int = width, top: Int = 0, bottom: Int = height): IntArray =
            IntArray(bottom - top) { i ->
                var c = 0
                val base = (top + i) * width
                for (x in left until right) if (on[base + x]) c++
                c
            }

        /** "On" pixels per column within rows [top, bottom) and columns [left, right). */
        fun colSums(top: Int, bottom: Int, left: Int = 0, right: Int = width): IntArray {
            val result = IntArray(right - left)
            for (y in top until bottom) {
                val base = y * width
                for (x in left until right) if (on[base + x]) result[x - left]++
            }
            return result
        }
    }

    /** Contiguous runs at/above [thresholdFraction] of the profile's peak, each collapsed to its centre. */
    private fun findPeaks(profile: IntArray, thresholdFraction: Double, minGap: Int): List<Int> {
        val maxVal = profile.maxOrNull() ?: return emptyList()
        if (maxVal == 0) return emptyList()
        val threshold = maxVal * thresholdFraction
        val rawPeaks = mutableListOf<Int>()
        var start = -1
        for (i in profile.indices) {
            val above = profile[i] >= threshold
            if (above && start < 0) {
                start = i
            } else if (!above && start >= 0) {
                rawPeaks += (start + i - 1) / 2
                start = -1
            }
        }
        if (start >= 0) rawPeaks += (start + profile.size - 1) / 2

        val merged = mutableListOf<Int>()
        for (p in rawPeaks) {
            if (merged.isNotEmpty() && p - merged.last() < minGap) {
                merged[merged.size - 1] = (merged.last() + p) / 2
            } else {
                merged += p
            }
        }
        return merged
    }

    private fun addEdges(peaks: List<Int>, extent: Int, edgeMargin: Int): List<Int> {
        if (peaks.isEmpty()) return emptyList()
        val result = peaks.toMutableList()
        if (result.first() > edgeMargin) result.add(0, 0)
        if (result.last() < extent - edgeMargin) result.add(extent)
        return result
    }

    private fun dropThinSegments(boundaries: List<Int>): List<Int> {
        if (boundaries.size < 2) return boundaries
        val result = mutableListOf(boundaries.first())
        for (i in 1 until boundaries.size) {
            val b = boundaries[i]
            if (b - result.last() >= MIN_SEGMENT_HEIGHT_PX) {
                result += b
            } else if (i == boundaries.size - 1) {
                result[result.size - 1] = b
            }
        }
        return result
    }

    private fun tightenMergedCellRect(binary: Binary, rowTop: Int, rowBottom: Int, left: Int, right: Int): CellRect {
        val rowHeight = rowBottom - rowTop
        val fullWidthRect = CellRect(left, rowTop, right, rowBottom)
        if (rowHeight <= 0 || right <= left) return fullWidthRect

        val profile = binary.colSums(rowTop, rowBottom, left, right)
        val threshold = rowHeight * MERGED_INK_THRESHOLD_FRACTION
        val searchStart = MERGED_BORDER_EXCLUSION_PX.coerceAtMost(profile.size)
        val searchEnd = (profile.size - MERGED_BORDER_EXCLUSION_PX).coerceAtLeast(searchStart)

        var minInk = -1
        var maxInk = -1
        for (i in searchStart until searchEnd) {
            if (profile[i] >= threshold) {
                if (minInk < 0) minInk = i
                maxInk = i
            }
        }
        if (minInk < 0) return fullWidthRect

        val tightLeft = (left + minInk - MERGED_TEXT_MARGIN_PX).coerceAtLeast(left)
        val tightRight = (left + maxInk + MERGED_TEXT_MARGIN_PX).coerceAtMost(right)
        return CellRect(tightLeft, rowTop, tightRight, rowBottom)
    }

    private fun hasInternalColumnDividers(
        binary: Binary,
        internalCols: List<Int>,
        rowTop: Int,
        rowBottom: Int,
        window: Int
    ): Boolean {
        if (internalCols.isEmpty()) return true
        val rowHeight = rowBottom - rowTop
        if (rowHeight <= 0) return false
        val colProfile = binary.colSums(rowTop, rowBottom)
        val threshold = rowHeight * ROW_INTERNAL_THRESHOLD_FRACTION
        return internalCols.any { colX ->
            val left = (colX - window).coerceAtLeast(0)
            val right = (colX + window).coerceAtMost(colProfile.size - 1)
            (left..right).any { colProfile[it] >= threshold }
        }
    }
}

/**
 * Turns per-cell OCR text (rows of the detected grid) into a [ScheduleDay]. The header row is the
 * first row with more than 2 cells; anything above it (a title bar) is dropped. Same rule as the
 * Android capture flow.
 */
fun scheduleDayFromCells(dayLabel: String, cells: List<List<String?>>): ScheduleDay {
    val headerIndex = cells.indexOfFirst { it.size > 2 }.let { if (it == -1) 0 else it }
    val columns = cells.getOrNull(headerIndex)?.drop(1)?.map { it?.trim().orEmpty() } ?: emptyList()
    val bodyCells = cells.drop(headerIndex + 1)
    return parseScheduleDay(buildJson(dayLabel, columns, bodyCells))
}
