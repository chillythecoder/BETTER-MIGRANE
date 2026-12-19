package com.chilly.bettermigrane

/**
 * Finds exact integer frame-pacing targets supported by the display refresh modes
 * reported by the headset. The runtime may still choose not to honor a requested
 * swap interval; callers must verify the resulting behavior on-device.
 */
object CadencePlanner {
    /**
     * Returns (display refresh Hz, swap interval) for an exact target.
     *
     * Intervals 1..8 are considered so lower targets such as 15 FPS can be mapped
     * on 90 Hz (90 / 6) or 120 Hz (120 / 8) display modes. The headset/runtime
     * ultimately decides which debug-property values it honors.
     */
    fun findCadence(
        targetFps: Int,
        supportedRefreshRates: List<Int>,
        maxSwapInterval: Int = 8
    ): Pair<Int, Int>? {
        if (targetFps !in 1..240 || maxSwapInterval < 1) return null

        return supportedRefreshRates
            .distinct()
            .filter { it > 0 }
            .flatMap { hz ->
                (1..maxSwapInterval).map { interval ->
                    Triple(hz, interval, hz / interval)
                }
            }
            .filter { (hz, interval, fps) -> hz % interval == 0 && fps == targetFps }
            .sortedWith(
                compareBy<Triple<Int, Int, Int>> { it.second }
                    .thenBy { it.first }
            )
            .firstOrNull()
            ?.let { it.first to it.second }
    }

    /** Returns every exact integer FPS target available for the supplied display modes. */
    fun supportedTargets(
        supportedRefreshRates: List<Int>,
        maxSwapInterval: Int = 8
    ): List<Int> {
        if (maxSwapInterval < 1) return emptyList()

        return supportedRefreshRates
            .distinct()
            .filter { it > 0 }
            .flatMap { hz ->
                (1..maxSwapInterval)
                    .filter { interval -> hz % interval == 0 }
                    .map { interval -> hz / interval }
            }
            .distinct()
            .sortedDescending()
    }
}
