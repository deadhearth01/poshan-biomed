package com.teamposhan.biomed.gaze

import kotlin.math.sqrt

/** The little linear algebra the engine needs. Matrices are arrays of rows. */
internal object Linear {

    /** Solves A·x = b for each column of [b], where [a] is symmetric positive definite. */
    fun solveSpd(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
        val n = a.size
        val l = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0..i) {
            var sum = a[i][j]
            for (k in 0 until j) sum -= l[i][k] * l[j][k]
            l[i][j] = if (i == j) sqrt(sum.coerceAtLeast(1e-12)) else sum / l[j][j]
        }
        val cols = b[0].size
        val x = Array(n) { b[it].copyOf() }
        for (c in 0 until cols) {
            for (i in 0 until n) {
                for (k in 0 until i) x[i][c] -= l[i][k] * x[k][c]
                x[i][c] /= l[i][i]
            }
            for (i in n - 1 downTo 0) {
                for (k in i + 1 until n) x[i][c] -= l[k][i] * x[k][c]
                x[i][c] /= l[i][i]
            }
        }
        return x
    }
}

fun median(values: List<Double>): Double {
    if (values.isEmpty()) return Double.NaN
    val s = values.sorted()
    val m = s.size / 2
    return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2
}

/** Pearson correlation, or null when either side does not vary. */
fun correlation(a: List<Double>, b: List<Double>): Double? {
    val n = minOf(a.size, b.size)
    if (n < 3) return null
    val ma = a.average()
    val mb = b.average()
    var ab = 0.0
    var aa = 0.0
    var bb = 0.0
    for (i in 0 until n) {
        ab += (a[i] - ma) * (b[i] - mb)
        aa += (a[i] - ma) * (a[i] - ma)
        bb += (b[i] - mb) * (b[i] - mb)
    }
    return if (aa < 1e-12 || bb < 1e-12) null else (ab / sqrt(aa * bb)).coerceIn(-1.0, 1.0)
}
