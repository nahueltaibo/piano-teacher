package com.nahueltaibo.pianoteacher.data

import java.time.LocalDate
import kotlin.math.roundToInt

const val DAILY_MINUTES = 10
const val LESSON_XP = 40

fun stars(percent: Int) = when { percent >= 95 -> 3; percent >= 80 -> 2; percent >= 50 -> 1; else -> 0 }

fun xp(percent: Int, level: Int) = if (percent == 0) 0 else ((10 + percent * 0.3) * (1 + (level - 1) * 0.1)).roundToInt()

/** Days played without a break. One missed day in any seven doesn't break it. */
fun streak(days: Set<LocalDate>, today: LocalDate): Int {
    var day = if (today in days) today else today.minusDays(1)
    var count = 0
    var missed: LocalDate? = null
    while (true) {
        if (day in days) count++
        else {
            val before = missed
            if (day.minusDays(1) !in days || before != null && day.plusDays(7) > before) return count
            missed = day
        }
        day = day.minusDays(1)
    }
}
