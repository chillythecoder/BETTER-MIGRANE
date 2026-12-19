package com.chilly.bettermigrane

/** Pure planner for supported headset refresh-rate / frame-swap cadence combinations. */
object CadencePlanner {
    /**
     * Returns (display refresh Hz, swap interval) when the target can be represented exactly.
     * Only positive intervals 1..3 are considered because those are the documented choices in
     * Meta's Horizon OS VR runtime debug settings. No system command is issued by this planner.
     */
    fun findCadence(targetFps: Int, supportedRefreshRates: List<Int>, maxSwapInterval: Int = 3): Pair<Int, Int>? {
        if (targetFps !in 1..240 || maxSwapInterval < 1) return null
        return supportedRefreshRates
            .distinct()
            .filter { it > 0 }
            .flatMap { hz -> (1..maxSwapInterval).map { interval -> Triple(hz, interval, hz / interval) } }
            .filter { (hz, interval, fps) -> hz % interval == 0 && fps == targetFps }
            .sortedWith(compareBy<Triple<Int, Int, Int>> { it.second }.thenBy { it.first })
            .firstOrNull()
            ?.let { it.first to it.second }
    }
}
