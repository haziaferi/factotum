package com.hazia.factotum.core.label

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One of the guided picker's colours, stored as [argb] (SPEC:R252). */
data class Swatch(val name: String, val argb: Long)

/**
 * The guided picker's eight colours (owner, 2026-12-03): drawn by R109's rule in either mode, any two stay at least
 * ΔE 12.1 apart for normal vision and the three colour-blind types (`docs/screens/m1/colour_cvd.py`).
 */
val GUIDED_SWATCHES: List<Swatch> = listOf(
    Swatch("Navy", 0xFF212F82), Swatch("Orange", 0xFFFFA659), Swatch("Sky", 0xFF90C9D3), Swatch("Brown", 0xFF54301F),
    Swatch("Lilac", 0xFFB180FC), Swatch("Grey", 0xFF717171), Swatch("Sage", 0xFF8FA782), Swatch("Rust", 0xFFA14206),
)

/**
 * A new label's colour (SPEC:R109), given the colours the live labels have on: the first of the guided eight none of
 * them wears, or, when all eight are worn, the one worn least, the first of those in the same order.
 */
fun nextColour(worn: List<Long>): Long {
    val wearers = worn.groupingBy { it }.eachCount()
    return GUIDED_SWATCHES.minBy { wearers[it.argb] ?: 0 }.argb
}

/** Below this CIEDE2000 distance two 8 dp dots read as one colour (`colour_cvd.py`). */
const val CLOSE_DELTA_E = 10.0

/** How a colour is seen: normal vision, or one of the three colour-blind types at full severity (Machado 2009). */
enum class Vision(private val m: List<Double>?) {
    NORMAL(null),
    PROTAN(listOf(0.152286, 1.052583, -0.204868, 0.114503, 0.786281, 0.099216, -0.003882, -0.048116, 1.051998)),
    DEUTAN(listOf(0.367322, 0.860646, -0.227968, 0.280085, 0.672501, 0.047413, -0.011820, 0.042940, 0.968881)),
    TRITAN(listOf(1.255528, -0.076749, -0.178779, -0.078411, 0.930809, 0.147602, 0.004733, 0.691367, 0.303900)),
    ;

    /** [argb] as this vision sees it, in sRGB. */
    fun seen(argb: Int): DoubleArray {
        val c = rgb(argb)
        val m = m ?: return c
        val r = lin(c[0])
        val g = lin(c[1])
        val b = lin(c[2])
        return DoubleArray(3) { i -> gam(m[3 * i] * r + m[3 * i + 1] * g + m[3 * i + 2] * b) }
    }
}

/**
 * The labels a colour is close to (SPEC:R252): each of [others] (a name and its stored colour) whose dot, drawn as
 * every one of [drawn] draws a stored colour (one per mode), comes within [CLOSE_DELTA_E] of [argb]'s for some
 * vision, with every vision it is close for. Never a refusal: the line only names them.
 */
fun closeLabels(argb: Int, others: List<Pair<String, Int>>, drawn: List<(Int) -> Int>): List<Pair<String, Set<Vision>>> =
    others.mapNotNull { (name, other) ->
        val near = drawn.flatMap { d -> Vision.entries.filter { v -> deltaE2000(lab(v.seen(d(argb))), lab(v.seen(d(other)))) < CLOSE_DELTA_E } }
        near.toSet().takeIf { it.isNotEmpty() }?.let { name to it }
    }

private fun rgb(argb: Int) = doubleArrayOf(((argb shr 16) and 0xFF) / 255.0, ((argb shr 8) and 0xFF) / 255.0, (argb and 0xFF) / 255.0)

private fun lin(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

private fun gam(v: Double): Double {
    val c = v.coerceIn(0.0, 1.0)
    return if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
}

/** sRGB as CIELAB, D65, as `colour_cvd.py` reads it. */
private fun lab(c: DoubleArray): DoubleArray {
    val r = lin(c[0])
    val g = lin(c[1])
    val b = lin(c[2])
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
    return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
}

private fun deg(r: Double) = r * 180 / PI

private fun rad(d: Double) = d * PI / 180

/** CIEDE2000 between two CIELAB colours. */
internal fun deltaE2000(l1: DoubleArray, l2: DoubleArray): Double {
    val (L1, a1, b1) = Triple(l1[0], l1[1], l1[2])
    val (L2, a2, b2) = Triple(l2[0], l2[1], l2[2])
    val cm = (hypot(a1, b1) + hypot(a2, b2)) / 2
    val g = 0.5 * (1 - sqrt(cm.pow(7) / (cm.pow(7) + 25.0.pow(7))))
    val a1p = a1 * (1 + g)
    val a2p = a2 * (1 + g)
    val c1p = hypot(a1p, b1)
    val c2p = hypot(a2p, b2)
    val h1p = (deg(atan2(b1, a1p)) + 360) % 360
    val h2p = (deg(atan2(b2, a2p)) + 360) % 360
    val dLp = L2 - L1
    val dCp = c2p - c1p
    var dh = h2p - h1p
    if (c1p * c2p == 0.0) dh = 0.0 else if (dh > 180) dh -= 360 else if (dh < -180) dh += 360
    val dHp = 2 * sqrt(c1p * c2p) * sin(rad(dh / 2))
    val lpm = (L1 + L2) / 2
    val cpm = (c1p + c2p) / 2
    val hs = h1p + h2p
    val hpm = when {
        c1p * c2p == 0.0 -> hs
        abs(h1p - h2p) <= 180 -> hs / 2
        hs < 360 -> (hs + 360) / 2
        else -> (hs - 360) / 2
    }
    val t = 1 - 0.17 * cos(rad(hpm - 30)) + 0.24 * cos(rad(2 * hpm)) + 0.32 * cos(rad(3 * hpm + 6)) - 0.20 * cos(rad(4 * hpm - 63))
    val dTheta = 30 * exp(-((hpm - 275) / 25).pow(2))
    val rc = 2 * sqrt(cpm.pow(7) / (cpm.pow(7) + 25.0.pow(7)))
    val sl = 1 + 0.015 * (lpm - 50).pow(2) / sqrt(20 + (lpm - 50).pow(2))
    val sc = 1 + 0.045 * cpm
    val sh = 1 + 0.015 * cpm * t
    val rt = -sin(rad(2 * dTheta)) * rc
    return sqrt((dLp / sl).pow(2) + (dCp / sc).pow(2) + (dHp / sh).pow(2) + rt * (dCp / sc) * (dHp / sh))
}

/** [argb] as `#RRGGBB`, for a custom colour's readout. */
fun hex(argb: Int): String = "#" + listOf(16, 8, 0).joinToString("") { ((argb shr it) and 0xFF).toString(16).padStart(2, '0').uppercase() }
