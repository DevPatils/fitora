package com.fitora.tracking.core

/** Route preview points: evenly strided, always keeping the first and last point. */
object RouteSimplifier {
  fun <T> stride(points: List<T>, maxPoints: Int): List<T> {
    require(maxPoints >= 2)
    if (points.size <= maxPoints) return points
    val step = (points.size - 1).toDouble() / (maxPoints - 1)
    return List(maxPoints) { i -> points[minOf(points.size - 1, Math.round(i * step).toInt())] }
  }
}
