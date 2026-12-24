package com.amitdevstudio.dlora.engine

/**
 * Token bucket shared by every connection that uses it. Throttling the reads makes TCP slow the server down.
 * The bucket holds at most one second of data, so a burst after an idle spell stays short.
 */
class SpeedLimiter(bytesPerSecond: Long = 0) {
    @Volatile
    var bytesPerSecond: Long = bytesPerSecond
        set(value) {
            field = value.coerceAtLeast(0)
            synchronized(this) { tokens = tokens.coerceAtMost(field.toDouble()) }
        }

    private var tokens = 0.0
    private var last = System.nanoTime()

    /** Blocks until [n] bytes may pass. Returns at once when there is no limit. */
    fun acquire(n: Int) {
        var need = n.toDouble()
        while (true) {
            val rate = bytesPerSecond
            if (rate <= 0) return
            val wait: Long
            synchronized(this) {
                val now = System.nanoTime()
                tokens = (tokens + (now - last) / 1e9 * rate).coerceAtMost(rate.toDouble())
                last = now
                val take = minOf(tokens, need)
                tokens -= take
                need -= take
                if (need <= 0.0) return
                wait = ((minOf(need, rate.toDouble()) / rate) * 1000).toLong().coerceIn(5, 250)
            }
            Thread.sleep(wait)
        }
    }
}
