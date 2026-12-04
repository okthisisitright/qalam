package com.qalam.privatejournal

/** Clock is injected so timeout behavior can be verified without sleeping. */
class Entrance(private val nowMillis: () -> Long) {
    private var started = 0L
    private var taps = 0
    private var triggered = false

    fun tap(): Boolean {
        if (triggered) return false
        val now = nowMillis()
        if (taps == 0 || now - started >= WINDOW_MILLIS || now < started) {
            started = now
            taps = 0
        }
        taps++
        if (taps != 8) return false
        triggered = true
        return true
    }

    fun reset() { started = 0L; taps = 0; triggered = false }

    companion object { const val WINDOW_MILLIS = 10_000L }
}
