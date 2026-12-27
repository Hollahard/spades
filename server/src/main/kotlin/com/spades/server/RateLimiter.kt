package com.spades.server

import java.util.concurrent.ConcurrentHashMap

/**
 * Sliding-window per-client rate limiter to mitigate WebSocket flood/spam attacks.
 */
class RateLimiter(
    private val maxRequests: Int = 20,
    private val windowMs: Long = 2_000L
) {
    private val timestampsByKey = ConcurrentHashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun allow(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val queue = timestampsByKey.getOrPut(key) { ArrayDeque() }
        while (queue.isNotEmpty() && nowMs - queue.first() > windowMs) {
            queue.removeFirst()
        }
        if (queue.size >= maxRequests) return false
        queue.addLast(nowMs)
        return true
    }
}
