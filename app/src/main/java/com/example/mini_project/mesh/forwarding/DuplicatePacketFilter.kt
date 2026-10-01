package com.example.mini_project.mesh.forwarding

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DuplicatePacketFilter(
    private val maxCacheSize: Int = 1000,
    private val retentionMillis: Long = 10 * 60 * 1000L // 10 minutes
) {
    private val seenCache = ConcurrentHashMap<UUID, Long>()

    @Synchronized
    fun isDuplicate(messageId: UUID): Boolean {
        pruneIfNecessary()
        return seenCache.containsKey(messageId)
    }

    @Synchronized
    fun markSeen(messageId: UUID): Boolean {
        pruneIfNecessary()
        val alreadySeen = seenCache.putIfAbsent(messageId, System.currentTimeMillis()) != null
        return !alreadySeen // Returns true if newly added, false if already seen
    }

    private fun pruneIfNecessary() {
        val now = System.currentTimeMillis()
        if (seenCache.size > maxCacheSize) {
            val iterator = seenCache.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value > retentionMillis) {
                    iterator.remove()
                }
            }
        }
    }

    fun clear() {
        seenCache.clear()
    }

    fun size(): Int = seenCache.size
}
