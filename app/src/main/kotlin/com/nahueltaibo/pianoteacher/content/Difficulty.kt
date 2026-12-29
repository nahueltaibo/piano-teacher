package com.nahueltaibo.pianoteacher.content

import com.nahueltaibo.pianoteacher.music.Note
import kotlin.math.abs
import kotlin.math.sqrt

/** The same sums as features() and level() in content/tools/score.py, with the numbers in level-weights.json. */
private val WEIGHTS = doubleArrayOf(
    -1.2315529734962456, 1.324333521814871, 0.007971967483658022, 0.9095921919073556, -0.014240045062007416,
    -0.020542494434835603, 0.5965352743358748, 1.9634008324920125, -0.3312742905713792, 0.9063777119163572,
)

/** How hard notes are to play, from 1 to 10. */
fun levelOf(right: List<Note>, left: List<Note>, bpm: Double): Int =
    Math.rint(features(right, left, bpm).zip(WEIGHTS.asList()).sumOf { (a, b) -> a * b }).toInt().coerceIn(if (left.isNotEmpty()) 2 else 1, 10)

private fun features(right: List<Note>, left: List<Note>, bpm: Double): List<Double> {
    val hands = listOf(right, left).filter { it.isNotEmpty() }
    val speed = mutableListOf<Double>()
    val together = mutableListOf<Double>()
    val leap = mutableListOf<Double>()
    val reach = mutableListOf<Int>()
    for (h in hands) {
        val on = h.groupBy({ it.start }, { it.pitch.midi }).toSortedMap()
        val times = on.keys.toList()
        var end = 0
        speed += times.mapIndexed { i, t -> while (end < times.size && times[end] < t + 2 / (60 / bpm)) end++; (end - i) / 2.0 }.at(.85)
        together += on.values.map { it.size }.average()
        reach += on.values.map { it.max() - it.min() }.at(.9)
        leap += on.values.map { it.average() }.zipWithNext { a, b -> abs(a - b) }.ifEmpty { listOf(0.0) }.at(.9)
    }
    val all = hands.flatten().map { it.pitch }
    val starts = listOf(right, left).map { h -> h.map { it.start }.toSet() }
    val any = starts[0] + starts[1]
    return listOf(
        1.0, sqrt(speed.max()), sqrt(speed.sum()), hands.size - 1.0, together.sumOf { it - 1 }, leap.max() / 12, reach.max() / 12.0,
        all.count { it.alter != 0 }.toDouble() / all.size,
        if (hands.size > 1) (any.size - starts[0].intersect(starts[1]).size).toDouble() / any.size else 0.0,
        minOf(all.toSet().size, 40) / 10.0,
    )
}

private fun <T : Comparable<T>> List<T>.at(share: Double) = sorted()[(size * share).toInt()]

/** The tune: the highest note at each moment, cut short where the next one starts. */
fun topLine(hand: List<Note>): List<Note> {
    val top = hand.filter { it.length > .06 }.groupBy { it.start }.toSortedMap().values.map { at -> at.maxBy { it.pitch.midi } }
    return top.mapIndexed { i, n -> top.getOrNull(i + 1)?.let { n.copy(length = Math.rint(minOf(n.length, it.start - n.start) * 1000) / 1000) } ?: n }
}
