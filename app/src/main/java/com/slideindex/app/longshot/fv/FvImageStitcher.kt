package com.slideindex.app.longshot.fv

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The page stitcher of FV's long screenshot, ported from `o5/f.java` (FV 1.7.0).
 *
 * A page is only known by its [FvRowSignature]: one number per row. Two pages of the same
 * content scrolled by some amount share a run of equal rows, and that run is the overlap
 * to cut. On top of plain matching FV detects two things that make the overlap exact:
 *
 * - a **fixed header** (an app bar, a toolbar) that appears at the top of every page and
 *   must not be appended twice;
 * - a **fixed tail** (a bottom bar) with the same problem at the other end.
 *
 * Both are found by comparing the previous page with the new one and are then required to
 * match on later pages; when they stop matching they are refined (trimmed) or dropped.
 *
 * The constants are FV's, on purpose:
 * - [MIN_ROWS] rows of context before a header/tail may be reported;
 * - [MISMATCH_TOLERANCE] of the rows of a candidate overlap may differ (never less than one);
 * - [REFINE_TOLERANCE] of a header/tail may differ and it is still accepted;
 * - [SECOND_SEARCH_OFFSET] is the shifted retry when the plain search fails, and a match
 *   exactly at twice that offset is rejected as a coincidence;
 * - [FvRowSignature.SAME_ROW_DELTA] is the row equality tolerance.
 *
 * The class holds no Android types and no bitmaps: callers feed signatures in, and keep
 * the pixels themselves. That keeps the whole algorithm unit-testable and lets the
 * capture loop decide how pages are stored.
 */
class FvImageStitcher(
    /**
     * Pixels of FV's 20dp guard: a header/tail shorter than this is ignored because it is
     * inside the part of the screen that status bars and rounded corners make unreliable.
     */
    private val headerTailGuardPx: Int = 0,
) {

    /** What one [analyze] found: how many rows to cut where, and how much is left. */
    data class Analysis(
        /** Rows of fixed header at the top of this page (already removed from [rows]). */
        val headerRows: Int,
        /** Rows of fixed tail at the bottom of this page (already removed from [rows]). */
        val tailRows: Int,
        /** Rows of [rows] that overlap the accumulated image. */
        val overlapRows: Int,
        /** The page signature with header and tail removed. */
        val rows: IntArray,
        /** [tailRows] as a fraction of the page, for trimming the accumulated image. */
        val tailRatio: Float,
        /** [overlapRows] as a fraction of the page, for trimming the accumulated image. */
        val overlapRatio: Float,
    ) {
        /** Whether this page looks identical to what the accumulated image already ends with. */
        fun coversWholePage(): Boolean = overlapRows >= rows.size

        override fun equals(other: Any?): Boolean =
            other is Analysis &&
                headerRows == other.headerRows &&
                tailRows == other.tailRows &&
                overlapRows == other.overlapRows &&
                rows.contentEquals(other.rows)

        override fun hashCode(): Int =
            ((headerRows * 31 + tailRows) * 31 + overlapRows) * 31 + rows.contentHashCode()
    }

    private var base: IntArray? = null
    private var firstPage: IntArray? = null
    private var header: IntArray? = null
    private var tail: IntArray? = null

    /** Header height forced from outside (the scrollable node's top gap), -1 when unused. */
    private var fixedHeaderRows: Int = -1

    /** Tail height forced from outside; FV never sets it, kept for fidelity. */
    private var fixedTailRows: Int = -1

    private var secondSearchOffset: Int = SECOND_SEARCH_OFFSET
    private var nodeGeneration: Int = 0
    private var seenNodeGeneration: Int = 0

    /** Drops everything. FV only clears the base; a new session starts from all-clear here. */
    fun reset() {
        base = null
        firstPage = null
        header = null
        tail = null
        fixedHeaderRows = -1
        fixedTailRows = -1
    }

    /** Remembers the first page's signature; FV's `l(Bitmap)`. */
    fun rememberFirstPage(rows: IntArray) {
        firstPage = rows
    }

    /**
     * Locks the header to [px] rows from the top. FV only applies this when the gap is
     * thicker than the 20dp guard; the caller passes the gap in pixels.
     */
    fun lockHeaderHeight(px: Int) {
        if (px > headerTailGuardPx) {
            header = null
            fixedHeaderRows = px
        }
    }

    /** FV's `n(int)`: the shifted retry distance, 50 by default. */
    fun setSecondSearchOffset(rows: Int) {
        secondSearchOffset = rows
    }

    /**
     * Reports that the scrollable node under the region changed (the app moved to another
     * list). FV uses this to drop a forced header and re-detect one.
     */
    fun onScrollableNodeChanged() {
        nodeGeneration++
    }

    /** The accumulated row signature, or null before the first page. */
    val accumulatedRows: IntArray? get() = base

    /**
     * Analyzes one page. [pageIndex] is 1 for the first captured page (FV's count after
     * the first screenshot), and [scrollRows] is how many rows the accessibility layer
     * observed the content to have scrolled since the previous page, or 0 when unknown.
     */
    fun analyze(rows: IntArray, pageIndex: Int, scrollRows: Int): Analysis {
        require(rows.isNotEmpty()) { "empty page signature" }
        val currentBase = base
        if (currentBase == null) {
            base = rows
            return Analysis(0, 0, 0, rows, 0f, 0f)
        }

        var signature = rows
        var foundHeader: Boolean
        if (header != null) {
            foundHeader = false
        } else {
            val source = firstPage ?: currentBase
            val candidate = findHeader(source, signature)
            if (candidate == null || isUniform(candidate, 0, candidate.size)) {
                foundHeader = false
            } else {
                header = candidate
                base = currentBase.copyOfRange(candidate.size, currentBase.size)
                foundHeader = true
            }
        }

        var scroll = scrollRows
        if (pageIndex == 1 && !foundHeader) scroll = 0

        if (!foundHeader) {
            foundHeader = if (header == null || fixedHeaderRows <= 0) {
                refineHeader(header, signature)
            } else {
                !nodeChanged()
            }
        }

        var headerRows = 0
        if (foundHeader) {
            headerRows = header?.size ?: 0
            signature = signature.copyOfRange(headerRows, signature.size)
        }

        val baseForTail = base ?: currentBase
        var foundTail: Boolean
        if (tail != null) {
            foundTail = false
        } else {
            val candidate = findTail(baseForTail, signature)
            if (candidate == null || isUniform(candidate, 0, candidate.size)) {
                foundTail = false
            } else {
                tail = candidate
                base = baseForTail.copyOfRange(0, baseForTail.size - candidate.size)
                foundTail = true
            }
        }
        if (!foundTail) {
            foundTail = refineTail(tail, signature)
            if (!foundTail && tail != null && fixedTailRows > 1 && !nodeChanged()) {
                foundTail = true
            }
        }

        var rest = signature
        var tailRows = 0
        if (foundTail) {
            tailRows = tail?.size ?: 0
            rest = signature.copyOfRange(0, signature.size - tailRows)
        }

        val baseForOverlap = base ?: currentBase
        val overlap: Int = if (scroll <= 0) {
            val length = min(baseForOverlap.size, rest.size)
            val start = max(0, baseForOverlap.size - length)
            var candidate = findOffset(start, length, baseForOverlap, rest, 0)
            if (candidate < 0) {
                candidate = findOffset(start, length, baseForOverlap, rest, secondSearchOffset)
                val diff = length - candidate
                if (diff == secondSearchOffset * 2 || diff == secondSearchOffset * 2 + 1) {
                    candidate = -1
                }
            }
            when {
                candidate < 0 -> 0
                candidate > 0 -> length - candidate
                else -> baseForOverlap.size
            }
        } else {
            rest.size - scroll
        }.coerceAtLeast(0)

        val total = (header?.size ?: 0) + (tail?.size ?: 0) + baseForOverlap.size
        val denominator = if (total > 0) total.toFloat() else 1f
        return Analysis(
            headerRows = headerRows,
            tailRows = tailRows,
            overlapRows = overlap,
            rows = rest,
            tailRatio = tailRows / denominator,
            overlapRatio = overlap / denominator,
        )
    }

    /** Appends the analyzed page to the accumulated signature, dropping its overlap. */
    fun commit(analysis: Analysis) {
        val currentBase = base ?: return
        if (analysis.rows === currentBase) return

        if ((analysis.headerRows == 0 && header != null) ||
            (analysis.tailRows == 0 && tail != null)
        ) {
            val head = header
            val middle = base
            val bottom = tail
            val merged = IntArray(
                (head?.size ?: 0) + (middle?.size ?: 0) + (bottom?.size ?: 0),
            )
            var at = 0
            if (head != null) {
                head.copyInto(merged, at)
                at += head.size
            }
            if (middle != null) {
                middle.copyInto(merged, at)
                at += middle.size
            }
            if (bottom != null) {
                bottom.copyInto(merged, at)
            }
            base = merged
            header = null
            tail = null
        }

        val accumulated = base ?: return
        val rest = analysis.rows
        val overlap = analysis.overlapRows.coerceIn(0, rest.size)
        val merged = IntArray(accumulated.size + rest.size - overlap)
        accumulated.copyInto(merged, 0)
        rest.copyInto(merged, accumulated.size, overlap, rest.size)
        base = merged
    }

    // ---------------------------------------------------------------- internals

    /**
     * FV's `c()`: the fixed header is the prefix of the previous page that differs from
     * this page from row [MIN_ROWS] on. A difference in the first [MIN_ROWS] rows, in the
     * last row, or within the guard distance is not taken as a header.
     */
    private fun findHeader(baseRows: IntArray, rows: IntArray): IntArray? {
        if (fixedHeaderRows > 0) {
            if (fixedHeaderRows > baseRows.size) return null
            markNodeSeen()
            return baseRows.copyOf(fixedHeaderRows)
        }
        val length = min(baseRows.size, rows.size)
        if (length < MIN_ROWS) return null
        for (i in MIN_ROWS until length) {
            if (baseRows[i] != rows[i] && !FvRowSignature.sameRow(baseRows[i], rows[i])) {
                if (i <= MIN_ROWS || i >= length - 1 || i <= headerTailGuardPx) break
                return baseRows.copyOf(i)
            }
        }
        return null
    }

    /** FV's `f()`: the fixed tail is the suffix that differs from this page's suffix. */
    private fun findTail(baseRows: IntArray, rows: IntArray): IntArray? {
        if (fixedTailRows > 0) {
            if (fixedTailRows > baseRows.size) return null
            markNodeSeen()
            return baseRows.copyOfRange(baseRows.size - fixedTailRows, baseRows.size)
        }
        val length = min(baseRows.size, rows.size)
        if (length < MIN_ROWS) return null
        for (i in 0 until length - MIN_ROWS) {
            val a = baseRows[baseRows.size - 1 - i]
            val b = rows[rows.size - 1 - i]
            if (a != b && !FvRowSignature.sameRow(a, b)) {
                if (i <= 0 || i >= length - 16 || i <= headerTailGuardPx) break
                return baseRows.copyOfRange(baseRows.size - i, baseRows.size)
            }
        }
        return null
    }

    /**
     * FV's `g()`: re-checks a known header against this page, trimming it when the tail of
     * the header is uniform (a solid app bar whose bottom rows all look alike).
     */
    private fun refineHeader(headerRows: IntArray?, rows: IntArray): Boolean {
        if (headerRows == null || rows.size < headerRows.size) return false
        if (headerRows.size < MIN_ROWS) return false
        val allowed = (headerRows.size * REFINE_TOLERANCE).toInt().coerceAtLeast(1)
        var differences = 0
        for (i in MIN_ROWS until headerRows.size) {
            if (headerRows[i] != rows[i] && !FvRowSignature.sameRow(headerRows[i], rows[i])) {
                if (i > 0 && i < headerRows.size - 1 &&
                    isUniform(headerRows, i, headerRows.size - i)
                ) {
                    header = headerRows.copyOf(i)
                    return true
                }
                differences++
            }
        }
        return differences <= allowed
    }

    /** FV's `h()`: the same re-check for the tail. */
    private fun refineTail(tailRows: IntArray?, rows: IntArray): Boolean {
        if (tailRows == null || rows.size < tailRows.size) return false
        val allowed = (tailRows.size * REFINE_TOLERANCE).toInt().coerceAtLeast(1)
        var differences = 0
        for (i in tailRows.indices) {
            val a = tailRows[tailRows.size - 1 - i]
            val b = rows[rows.size - 1 - i]
            if (a != b && !FvRowSignature.sameRow(a, b)) {
                if (i > 0 && i < tailRows.size - 1 &&
                    isUniform(tailRows, 0, tailRows.size - i)
                ) {
                    tail = tailRows.copyOfRange(tailRows.size - i, tailRows.size)
                    return true
                }
                differences++
            }
        }
        return differences <= allowed
    }

    /**
     * FV's `b()`: finds the first offset at which the end of [baseRows] can be aligned with
     * [rows]. A match found at offset zero is always accepted; a later match is rejected
     * when the matched rows are uniform, because a blank strip matches anywhere.
     */
    private fun findOffset(
        start: Int,
        length: Int,
        baseRows: IntArray,
        rows: IntArray,
        ignore: Int,
    ): Int {
        val limit = length - ignore
        var candidate = 0
        while (candidate < limit) {
            val checkLength = limit - candidate
            var allowed = (checkLength * MISMATCH_TOLERANCE).toInt()
            if (allowed == 0 || checkLength < 100) allowed = 1
            var mismatches = 0
            var matched = true
            var x = ignore
            while (x < checkLength) {
                val a = baseRows[start + candidate + x]
                val b = rows[x]
                if (a != b && !FvRowSignature.sameRow(a, b)) {
                    mismatches++
                    if (mismatches >= allowed) {
                        matched = false
                        break
                    }
                }
                x++
            }
            if (matched) {
                if (candidate <= 0 || !isUniform(rows, ignore, checkLength)) return candidate
                return -1
            }
            candidate++
        }
        return -1
    }

    /** FV's `i()`: whether every row in the window is alike. */
    private fun isUniform(rows: IntArray, from: Int, length: Int): Boolean {
        if (length <= 0) return true
        val first = rows[from]
        for (i in 0 until length) {
            val value = rows[from + i]
            if (first != value && !FvRowSignature.sameRow(first, value)) return false
        }
        return true
    }

    /** FV's `j()`: whether the scrollable node changed since the forced header was set. */
    private fun nodeChanged(): Boolean {
        if (nodeGeneration == seenNodeGeneration) return false
        seenNodeGeneration = nodeGeneration
        fixedHeaderRows = -1
        return true
    }

    private fun markNodeSeen() {
        seenNodeGeneration = nodeGeneration
    }

    companion object {
        /** Rows of context a header/tail must have before it is reported. */
        const val MIN_ROWS = 15

        /** Fraction of a candidate overlap's rows allowed to differ. */
        const val MISMATCH_TOLERANCE = 0.2f

        /** Fraction of an existing header/tail's rows allowed to differ and still be kept. */
        const val REFINE_TOLERANCE = 0.03f

        /** Shifted retry distance when the plain overlap search fails. */
        const val SECOND_SEARCH_OFFSET = 50
    }
}
