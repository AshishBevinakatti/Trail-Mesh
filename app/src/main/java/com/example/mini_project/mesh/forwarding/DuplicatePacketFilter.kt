package com.example.mini_project.mesh.forwarding

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Deduplicates mesh packets.
 *
 * Normal packets are identified by their message UUID alone (a retried TEXT
 * message must be suppressed). Chunked packets such as IMAGE_CHUNK share one
 * transfer UUID for the whole image, so they must be identified by
 * `messageId + sequence/type`; otherwise every chunk after the first is
 * dropped as a duplicate.
 */
class DuplicatePacketFilter(
    private val maxCacheSize: Int = 8192,
    private val retentionMillis: Long = 10 * 60 * 1000L // 10 minutes
) {
    private val seenCache = ConcurrentHashMap<String, Long>()

    @Synchronized
    fun isDuplicate(messageId: UUID): Boolean = isDuplicate(messageId.toString())

    @Synchronized
    fun isDuplicate(key: String): Boolean {
        pruneIfNecessary()
        return seenCache.containsKey(key)
    }

    @Synchronized
    fun markSeen(messageId: UUID): Boolean = markSeen(messageId.toString())

    /** Returns true if newly added, false if already seen. */
    @Synchronized
    fun markSeen(key: String): Boolean {
        pruneIfNecessary()
        val alreadySeen = seenCache.putIfAbsent(key, System.currentTimeMillis()) != null
        return !alreadySeen
    }

    private fun pruneIfNecessary() {
        val now = System.currentTimeMillis()
        if (seenCache.size <= maxCacheSize) return

        // Drop expired entries first.
        val iterator = seenCache.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > retentionMillis) {
                iterator.remove()
            }
        }

        // Still over budget? Drop oldest entries so an image transfer with
        // thousands of chunks cannot grow this map without bound.
        if (seenCache.size <= maxCacheSize) return
        val targetSize = (maxCacheSize * 3) / 4
        val oldest = seenCache.entries
            .sortedBy { it.value }
            .take((seenCache.size - targetSize).coerceAtLeast(1))
        oldest.forEach { seenCache.remove(it.key, it.value) }
    }

    fun clear() {
        seenCache.clear()
    }

    fun size(): Int = seenCache.size
}
