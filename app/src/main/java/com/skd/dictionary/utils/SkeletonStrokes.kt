package com.skd.dictionary.utils

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Works out the lines a letter is drawn with, from a picture of the letter, so that any script
 * can be traced line by line the way the English letters are.
 *
 * The picture is thinned to a one-cell-wide skeleton, the skeleton is split into lines where it
 * branches, small stubs are dropped, and lines that run straight through a branch are joined.
 * The lines are then put in a writing order: left to right (or right to left), top to bottom,
 * the line along the top of a Devanagari or Bengali letter last, and dots at the very end.
 *
 * This is pure arithmetic on a grid, so it is the same on every phone and can be tested.
 */
object SkeletonStrokes {

    /** @param thickness how wide the letter's own lines are, in board units */
    class Result(val strokes: List<Stroke>, val thickness: Float)

    /**
     * @param ink the letter, true where it is filled; [width] x [height] cells, with an empty border
     * @param cell board units to a cell
     * @param rightToLeft the script is written from the right
     * @param headline the script hangs its letters from a line along the top
     * @return null when nothing could be found, so the caller can fall back to colouring in
     */
    fun trace(
        ink: BooleanArray,
        width: Int,
        height: Int,
        cell: Float,
        rightToLeft: Boolean,
        headline: Boolean
    ): Result? {
        if (ink.none { it }) return null
        val skeleton = thin(ink, width, height)
        val radius = meanRadius(ink, skeleton, width, height)
        val spur = max(4f, 2f * radius + 2f)

        val graph = Graph.of(skeleton, width, height) ?: return null
        graph.prune(spur)
        graph.joinStraight()

        val thickness = 2f * radius * cell
        val lines = ArrayList<Piece>()
        for (edge in graph.edges) {
            var points = edge.pts.map { Pt(it.x * cell, it.y * cell) }
            if (edge.a == edge.b) {
                // A ring: on its own it starts at the top; either way it runs against the clock.
                val alone = graph.degree(edge.a) == 2
                points = loop(points, alone)
            } else {
                // The skeleton stops about half a line short of a free end; carry on to the end.
                if (graph.degree(edge.a) == 1) points = extend(points, atEnd = false, by = 0.7f * radius * cell)
                if (graph.degree(edge.b) == 1) points = extend(points, atEnd = true, by = 0.7f * radius * cell)
                points = orient(points, rightToLeft)
            }
            lines += Piece(points)
        }
        for (dot in graph.dots) {
            val x = dot.x * cell
            val y = dot.y * cell
            lines += Piece(listOf(Pt(x - DOT_REACH, y), Pt(x + DOT_REACH, y)), isDot = true)
        }
        if (lines.isEmpty()) return null

        // The line along the top of a Devanagari or Bengali letter is drawn last, as its own line,
        // so the stems under it are drawn one by one instead of as one long bent line.
        var top: Piece? = null
        if (headline) {
            val bandRow = findHeadline(skeleton, width, height)
            val cut = bandRow?.let {
                cutBand(lines.filter { p -> !p.isDot }, it * cell, max(1.6f, 0.9f * radius) * cell, thickness, radius * cell, rightToLeft)
            }
            if (cut != null) {
                lines.removeAll { !it.isDot }
                lines += cut.pieces
                top = cut.headline
            }
        }

        for (piece in lines) if (!piece.isDot) piece.isDot = piece.length() < DOT_LENGTH * thickness
        val body = lines.filter { !it.isDot }
            .sortedBy { start -> start.points.first().let { if (rightToLeft) -it.x + 0.5f * it.y else it.x + 0.5f * it.y } }
        val ordered = body + listOfNotNull(top) +
            lines.filter { it.isDot }.sortedBy { piece -> piece.points.first().let { if (rightToLeft) -it.x else it.x } }

        val strokes = ordered.map { resample(smooth(it.points)) }.filter { it.size >= 2 }
        return if (strokes.isEmpty()) null else Result(strokes, thickness)
    }

    /**
     * The row (in cells) of the line along the top of the letter, or null when there is none: a
     * level run of the skeleton in the upper part that is most of the letter's width.
     */
    private fun findHeadline(skeleton: BooleanArray, w: Int, h: Int): Float? {
        var minX = w; var maxX = -1; var minY = h; var maxY = -1
        val rows = IntArray(h)
        for (i in skeleton.indices) if (skeleton[i]) {
            val x = i % w
            val y = i / w
            minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y)
            rows[y]++
        }
        if (maxX < 0) return null
        val spanX = maxX - minX + 1
        val spanY = maxY - minY + 1
        if (spanX < 10 || spanY < 6) return null
        var bestRow = -1
        var best = 0
        for (y in minY..(minY + (HEADLINE_ZONE * spanY).toInt())) {
            val count = rows[y] + (if (y > 0) rows[y - 1] else 0) + (if (y < h - 1) rows[y + 1] else 0)
            if (count > best) { best = count; bestRow = y }
        }
        if (bestRow < 0 || best < HEADLINE_SHARE * spanX) return null
        var sum = 0f
        var cells = 0
        for (y in max(0, bestRow - 1)..min(h - 1, bestRow + 1)) { sum += (y + 0.5f) * rows[y]; cells += rows[y] }
        return sum / cells
    }

    private class Cut(val pieces: List<Piece>, val headline: Piece)

    /**
     * Takes the part of each line that runs along the top out of it. What is left above or below
     * is drawn from the top line outwards. Returns the lines left and the top line itself.
     */
    private fun cutBand(pieces: List<Piece>, bandY: Float, tol: Float, thickness: Float, reach: Float, rightToLeft: Boolean): Cut? {
        val out = ArrayList<Piece>()
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        for (piece in pieces) {
            val pts = piece.points
            val closed = pts.size > 2 && pts.first() == pts.last()
            val inBand = BooleanArray(pts.size) { abs(pts[it].y - bandY) <= tol }
            if (closed || inBand.none { it }) { out += piece; continue }

            // A line that only crosses the top line, and goes on beyond it, stays in one piece.
            var i = 0
            while (i < pts.size) {
                if (!inBand[i]) { i++; continue }
                var j = i
                while (j + 1 < pts.size && inBand[j + 1]) j++
                if (i > 0 && j < pts.lastIndex && length(pts, i, j) < CROSSING * thickness) for (k in i..j) inBand[k] = false
                i = j + 1
            }

            i = 0
            while (i < pts.size) {
                var j = i
                while (j + 1 < pts.size && inBand[j + 1] == inBand[i]) j++
                if (inBand[i]) {
                    for (k in i..j) { minX = min(minX, pts[k].x); maxX = max(maxX, pts[k].x) }
                } else {
                    val part = ArrayList(pts.subList(i, j + 1))
                    // The part meets the top line: carry it up to the line, so it starts on it.
                    if (i > 0) part.add(0, Pt(pts[i].x, bandY))
                    if (j < pts.lastIndex) part.add(Pt(pts[j].x, bandY))
                    if (length(part, 0, part.lastIndex) >= 1.5f * tol) out += Piece(orient(part, rightToLeft))
                }
                i = j + 1
            }
        }
        if (minX > maxX) return null
        return Cut(out, Piece(listOf(Pt(minX - reach * 0.7f, bandY), Pt(maxX + reach * 0.7f, bandY))))
    }

    private fun length(points: List<Pt>, from: Int, to: Int): Float {
        var sum = 0f
        for (i in from + 1..to) sum += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        return sum
    }

    // ---- thinning ----

    /** Zhang and Suen's thinning: peels the outline away until a line one cell wide is left. */
    fun thin(ink: BooleanArray, w: Int, h: Int): BooleanArray {
        val p = ink.copyOf()
        val ring = IntArray(8)
        var changed = true
        while (changed) {
            changed = false
            for (pass in 0..1) {
                val remove = ArrayList<Int>()
                for (y in 1 until h - 1) for (x in 1 until w - 1) {
                    val i = y * w + x
                    if (!p[i]) continue
                    // Clockwise from the cell above: N, NE, E, SE, S, SW, W, NW.
                    ring[0] = bit(p[i - w]); ring[1] = bit(p[i - w + 1]); ring[2] = bit(p[i + 1])
                    ring[3] = bit(p[i + w + 1]); ring[4] = bit(p[i + w]); ring[5] = bit(p[i + w - 1])
                    ring[6] = bit(p[i - 1]); ring[7] = bit(p[i - w - 1])
                    val neighbours = ring.sum()
                    if (neighbours < 2 || neighbours > 6) continue
                    var steps = 0
                    for (k in 0 until 8) if (ring[k] == 0 && ring[(k + 1) % 8] == 1) steps++
                    if (steps != 1) continue
                    val keep = if (pass == 0) {
                        ring[0] * ring[2] * ring[4] == 0 && ring[2] * ring[4] * ring[6] == 0
                    } else {
                        ring[0] * ring[2] * ring[6] == 0 && ring[0] * ring[4] * ring[6] == 0
                    }
                    if (keep) remove += i
                }
                if (remove.isNotEmpty()) changed = true
                for (i in remove) p[i] = false
            }
        }
        return tidy(p, w, h)
    }

    /**
     * Thinning leaves a small triangle of cells at every bend. A cell whose neighbours already
     * touch one another adds nothing, so it goes; then a bend is one cell and a branch is a branch.
     */
    private fun tidy(p: BooleanArray, w: Int, h: Int): BooleanArray {
        // The eight neighbours in order around the cell.
        val dx = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        val dy = intArrayOf(-1, -1, 0, 1, 1, 1, 0, -1)
        val here = BooleanArray(8)
        var changed = true
        while (changed) {
            changed = false
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                if (!p[y * w + x]) continue
                var count = 0
                for (k in 0 until 8) {
                    here[k] = p[(y + dy[k]) * w + x + dx[k]]
                    if (here[k]) count++
                }
                if (count < 2) continue
                // Do the neighbours already touch one another, all in one group?
                var groups = 0
                val seen = BooleanArray(8)
                for (k in 0 until 8) {
                    if (!here[k] || seen[k]) continue
                    groups++
                    val open = ArrayDeque<Int>()
                    open += k
                    seen[k] = true
                    while (open.isNotEmpty()) {
                        val a = open.removeFirst()
                        for (b in 0 until 8) {
                            if (here[b] && !seen[b] && abs(dx[a] - dx[b]) <= 1 && abs(dy[a] - dy[b]) <= 1) {
                                seen[b] = true
                                open += b
                            }
                        }
                    }
                }
                if (groups == 1) {
                    p[y * w + x] = false
                    changed = true
                }
            }
        }
        return p
    }

    private fun bit(b: Boolean) = if (b) 1 else 0

    /** The average half-width of the letter's lines, in cells, from a distance map. */
    private fun meanRadius(ink: BooleanArray, skeleton: BooleanArray, w: Int, h: Int): Float {
        val big = 1 shl 20
        val d = IntArray(w * h) { if (ink[it]) big else 0 }
        fun at(x: Int, y: Int) = if (x < 0 || y < 0 || x >= w || y >= h) 0 else d[y * w + x]
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (d[i] == 0) continue
            d[i] = minOf(d[i], at(x - 1, y) + 3, at(x - 1, y - 1) + 4, at(x, y - 1) + 3, at(x + 1, y - 1) + 4)
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
            val i = y * w + x
            if (d[i] == 0) continue
            d[i] = minOf(d[i], at(x + 1, y) + 3, at(x + 1, y + 1) + 4, at(x, y + 1) + 3, at(x - 1, y + 1) + 4)
        }
        var sum = 0f
        var count = 0
        for (i in skeleton.indices) if (skeleton[i]) {
            sum += d[i] / 3f
            count++
        }
        return if (count == 0) 1f else max(1f, sum / count)
    }

    // ---- the skeleton as lines and branch points ----

    private class Edge(var a: Int, var b: Int, var pts: List<Pt>) {
        fun length(): Float {
            var sum = 0f
            for (i in 1 until pts.size) sum += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
            return sum
        }
    }

    private class Graph(val nodes: MutableList<Pt>, val edges: MutableList<Edge>, val dots: List<Pt>) {

        fun degree(n: Int): Int = edges.sumOf { (if (it.a == n) 1 else 0) + (if (it.b == n) 1 else 0) }

        /** Drops stubs left by thinning, merges branch points that sit close together. */
        fun prune(spur: Float) {
            var changed = true
            while (changed) {
                changed = false
                val stub = edges.firstOrNull { e ->
                    e.a != e.b && e.length() < spur &&
                        ((degree(e.a) == 1 && degree(e.b) >= 3) || (degree(e.b) == 1 && degree(e.a) >= 3))
                }
                if (stub != null) {
                    edges.remove(stub)
                    changed = true
                    continue
                }
                val close = edges.firstOrNull { e ->
                    e.a != e.b && e.length() < spur * 0.8f && degree(e.a) >= 3 && degree(e.b) >= 3
                }
                if (close != null) {
                    contract(close)
                    changed = true
                    continue
                }
                val through = nodes.indices.firstOrNull { n ->
                    val here = edges.filter { it.a == n || it.b == n }
                    degree(n) == 2 && here.size == 2
                }
                if (through != null) {
                    val here = edges.filter { it.a == through || it.b == through }
                    val joined = join(here[0], through, here[1])
                    edges.removeAll(here.toSet())
                    edges += joined
                    changed = true
                }
            }
        }

        private fun contract(edge: Edge) {
            val keep = edge.a
            val drop = edge.b
            nodes[keep] = Pt((nodes[keep].x + nodes[drop].x) / 2f, (nodes[keep].y + nodes[drop].y) / 2f)
            edges.remove(edge)
            for (e in edges) {
                if (e.a == drop) { e.a = keep; e.pts = listOf(nodes[keep]) + e.pts.drop(1) }
                if (e.b == drop) { e.b = keep; e.pts = e.pts.dropLast(1) + nodes[keep] }
            }
        }

        /** Where lines cross or branch, lines that carry straight on are joined into one. */
        fun joinStraight() {
            for (n in nodes.indices) {
                while (degree(n) >= 2) {
                    val ends = ArrayList<Pair<Edge, Boolean>>()
                    for (e in edges) {
                        if (e.a == n) ends += e to true
                        if (e.b == n) ends += e to false
                    }
                    var best: Triple<Int, Int, Float>? = null
                    for (i in ends.indices) for (j in i + 1 until ends.size) {
                        if (ends[i].first === ends[j].first) continue
                        val cos = dot(heading(ends[i]), heading(ends[j]))
                        if (cos < STRAIGHT && (best == null || cos < best.third)) best = Triple(i, j, cos)
                    }
                    val pair = best ?: break
                    val e1 = ends[pair.first].first
                    val e2 = ends[pair.second].first
                    val joined = join(e1, n, e2)
                    edges.remove(e1)
                    edges.remove(e2)
                    edges += joined
                }
            }
        }

        /** The way an edge leaves a branch point, as a unit vector. */
        private fun heading(end: Pair<Edge, Boolean>): Pair<Float, Float> {
            val pts = if (end.second) end.first.pts else end.first.pts.reversed()
            val from = pts[0]
            var target = pts.last()
            for (p in pts) if (hypot(p.x - from.x, p.y - from.y) >= HEADING_REACH) { target = p; break }
            val dx = target.x - from.x
            val dy = target.y - from.y
            val len = hypot(dx, dy)
            return if (len == 0f) 0f to 0f else dx / len to dy / len
        }

        private fun dot(a: Pair<Float, Float>, b: Pair<Float, Float>) = a.first * b.first + a.second * b.second

        /** One edge made of two that meet at [node]. */
        private fun join(first: Edge, node: Int, second: Edge): Edge {
            val before = if (first.b == node) first.pts else first.pts.reversed()
            val start = if (first.b == node) first.a else first.b
            val after = if (second.a == node) second.pts else second.pts.reversed()
            val end = if (second.a == node) second.b else second.a
            return Edge(start, end, before + after.drop(1))
        }

        companion object {
            /** Reads the skeleton cells into branch points (ends and junctions) and the lines between them. */
            fun of(skeleton: BooleanArray, w: Int, h: Int): Graph? {
                val deg = IntArray(w * h)
                val offsets = intArrayOf(-w - 1, -w, -w + 1, -1, 1, w - 1, w, w + 1)
                fun neighbours(i: Int): List<Int> {
                    val x = i % w
                    val y = i / w
                    val out = ArrayList<Int>(8)
                    for (k in offsets.indices) {
                        val j = i + offsets[k]
                        val nx = j % w
                        val ny = j / w
                        if (j < 0 || j >= w * h) continue
                        if (abs(nx - x) > 1 || abs(ny - y) > 1) continue
                        if (skeleton[j]) out += j
                    }
                    return out
                }
                for (i in skeleton.indices) if (skeleton[i]) deg[i] = neighbours(i).size

                val nodeOf = IntArray(w * h) { -1 }
                val nodes = ArrayList<Pt>()
                val dots = ArrayList<Pt>()
                fun centre(i: Int) = Pt(i % w + 0.5f, i / w + 0.5f)

                // Junction cells that touch form one branch point; every end is its own.
                for (i in skeleton.indices) {
                    if (!skeleton[i] || nodeOf[i] != -1) continue
                    when {
                        deg[i] == 0 -> dots += centre(i)
                        deg[i] == 1 -> { nodeOf[i] = nodes.size; nodes += centre(i) }
                        deg[i] >= 3 -> {
                            val id = nodes.size
                            val members = ArrayList<Int>()
                            val queue = ArrayDeque<Int>()
                            queue += i
                            nodeOf[i] = id
                            while (queue.isNotEmpty()) {
                                val c = queue.removeFirst()
                                members += c
                                for (n in neighbours(c)) if (deg[n] >= 3 && nodeOf[n] == -1) {
                                    nodeOf[n] = id
                                    queue += n
                                }
                            }
                            nodes += Pt(members.map { it % w + 0.5f }.average().toFloat(), members.map { it / w + 0.5f }.average().toFloat())
                        }
                    }
                }

                val edges = ArrayList<Edge>()
                val used = BooleanArray(w * h)
                val zeroLength = HashSet<Long>()
                for (start in skeleton.indices) {
                    val a = nodeOf[start]
                    if (!skeleton[start] || a == -1) continue
                    for (first in neighbours(start)) {
                        if (nodeOf[first] == a) continue
                        if (nodeOf[first] != -1) {
                            val b = nodeOf[first]
                            val key = min(a, b).toLong() * 100000L + max(a, b)
                            if (zeroLength.add(key)) edges += Edge(a, b, listOf(nodes[a], nodes[b]))
                            continue
                        }
                        if (used[first]) continue
                        val pts = ArrayList<Pt>()
                        pts += nodes[a]
                        var prev = start
                        var cur = first
                        var end = -1
                        while (true) {
                            used[cur] = true
                            pts += centre(cur)
                            val next = neighbours(cur).firstOrNull { it != prev && (nodeOf[it] != -1 || !used[it]) }
                            if (next == null) break
                            if (nodeOf[next] != -1) { end = nodeOf[next]; break }
                            prev = cur
                            cur = next
                        }
                        if (end == -1) continue
                        pts += nodes[end]
                        edges += Edge(a, end, pts)
                    }
                }

                // Cells left over lie on a ring with no branch point on it.
                for (i in skeleton.indices) {
                    if (!skeleton[i] || nodeOf[i] != -1 || used[i]) continue
                    val id = nodes.size
                    nodes += centre(i)
                    nodeOf[i] = id
                    val pts = ArrayList<Pt>()
                    pts += centre(i)
                    var prev = i
                    var cur = neighbours(i).firstOrNull { !used[it] } ?: continue
                    while (cur != i) {
                        used[cur] = true
                        pts += centre(cur)
                        val next = neighbours(cur).firstOrNull { it != prev && (it == i || !used[it]) } ?: break
                        prev = cur
                        cur = next
                    }
                    pts += centre(i)
                    edges += Edge(id, id, pts)
                }
                if (edges.isEmpty() && dots.isEmpty()) return null
                return Graph(nodes, edges, dots)
            }
        }
    }

    // ---- turning edges into strokes ----

    private class Piece(var points: List<Pt>, var isDot: Boolean = false) {
        fun length(): Float {
            var sum = 0f
            for (i in 1 until points.size) sum += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
            return sum
        }
    }

    private fun bounds(points: List<Pt>) =
        floatArrayOf(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })

    /** A line is drawn from its upper end, or from the end the writing starts at. */
    private fun orient(points: List<Pt>, rightToLeft: Boolean): List<Pt> {
        fun key(p: Pt) = p.y + (if (rightToLeft) -0.35f else 0.35f) * p.x
        return if (key(points.last()) < key(points.first())) points.reversed() else points
    }

    /** A ring runs against the clock; on its own it starts at its top. */
    private fun loop(points: List<Pt>, alone: Boolean): List<Pt> {
        var ring = if (points.size > 2 && points.first() == points.last()) points.dropLast(1) else points
        if (ring.size < 3) return points
        var area = 0f
        for (i in ring.indices) {
            val p = ring[i]
            val q = ring[(i + 1) % ring.size]
            area += p.x * q.y - q.x * p.y
        }
        // Down the screen is up in y, so a positive area is a turn with the clock.
        if (area > 0f) ring = ring.reversed()
        if (alone) {
            val top = ring.indices.minByOrNull { ring[it].y } ?: 0
            ring = ring.drop(top) + ring.take(top)
        }
        return ring + ring.first()
    }

    private fun extend(points: List<Pt>, atEnd: Boolean, by: Float): List<Pt> {
        if (points.size < 2) return points
        val ordered = if (atEnd) points else points.reversed()
        val tip = ordered.last()
        var from = ordered[max(0, ordered.size - 1 - TANGENT_SPAN)]
        if (from == tip) from = ordered[ordered.size - 2]
        val dx = tip.x - from.x
        val dy = tip.y - from.y
        val len = hypot(dx, dy)
        if (len == 0f) return points
        val extra = Pt(tip.x + dx / len * by, tip.y + dy / len * by)
        val longer = ordered + extra
        return if (atEnd) longer else longer.reversed()
    }

    /** Evens out the staircase a pixel grid leaves, keeping both ends where they are. */
    private fun smooth(points: List<Pt>): List<Pt> {
        var current = points
        repeat(SMOOTHING) {
            if (current.size < 3) return current
            current = current.mapIndexed { i, p ->
                if (i == 0 || i == current.lastIndex) p
                else Pt((current[i - 1].x + p.x + current[i + 1].x) / 3f, (current[i - 1].y + p.y + current[i + 1].y) / 3f)
            }
        }
        return current
    }

    /** Points a fixed distance apart along the line, as the English letters have. */
    private fun resample(points: List<Pt>): Stroke {
        val out = ArrayList<Pt>()
        out += points.first()
        var carried = 0f
        for (i in 1 until points.size) {
            var from = points[i - 1]
            val to = points[i]
            var segment = hypot(to.x - from.x, to.y - from.y)
            while (carried + segment >= STEP) {
                val t = (STEP - carried) / segment
                val p = Pt(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
                out += p
                from = p
                segment = hypot(to.x - from.x, to.y - from.y)
                carried = 0f
            }
            carried += segment
        }
        val last = points.last()
        if (hypot(last.x - out.last().x, last.y - out.last().y) > 1f) out += last
        if (out.size < 2) out += Pt(last.x + 1f, last.y)
        return out
    }

    /** Two lines leaving a branch point carry straight on when this far from folding back. */
    private const val STRAIGHT = -0.62f
    private const val HEADING_REACH = 5f
    private const val STEP = 8f
    private const val SMOOTHING = 3
    private const val TANGENT_SPAN = 4
    private const val DOT_REACH = 4f
    private const val DOT_LENGTH = 1.6f

    /** How far down the letter the top line may be, and how much of the width it must cover. */
    private const val HEADLINE_ZONE = 0.45f
    private const val HEADLINE_SHARE = 0.55f

    /** A line that crosses the top line in less than this many line widths is not cut. */
    private const val CROSSING = 2.5f
}
