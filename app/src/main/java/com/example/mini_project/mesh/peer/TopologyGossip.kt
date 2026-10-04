package com.example.mini_project.mesh.peer

/**
 * Topology gossip codec (PEER_INFO v2).
 *
 * Nodes periodically broadcast their known same-trek neighbor list so that
 * far peers become routable: when B advertises [A, C], A merges the B-C edge
 * and BFS can then resolve A -> B -> C without A ever hearing C's beacons.
 *
 * Wire format is minimal hand-rolled JSON (no extra dependencies):
 *   {"v":2,"name":"Ash","neighbors":["TM-A4F","TM-B11"]}
 *
 * Backward compatibility: receivers that cannot parse the payload fall back
 * to treating the whole payload as a plain display name (v1 behavior), and
 * v1 senders' plain-name payloads parse as name-only gossip with no neighbors.
 */
object TopologyGossip {

    data class Gossip(val displayName: String, val neighbors: List<String>)

    fun build(displayName: String, neighborIds: Collection<String>): ByteArray {
        val sb = StringBuilder("{\"v\":2,\"name\":\"")
        sb.append(escape(displayName.trim().take(10)))
        sb.append("\",\"neighbors\":[")
        neighborIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEachIndexed { i, id ->
            if (i > 0) sb.append(',')
            sb.append('"').append(escape(id)).append('"')
        }
        sb.append("]}")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun parse(payload: ByteArray): Gossip? {
        val raw = try { String(payload, Charsets.UTF_8) } catch (e: Exception) { return null }
        if (!raw.contains("\"v\":2")) return null
        val name = extractString(raw, "\"name\"") ?: return null
        val neighbors = extractArray(raw, "\"neighbors\"") ?: return null
        return Gossip(name, neighbors)
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun extractString(json: String, key: String): String? {
        val k = json.indexOf(key)
        if (k < 0) return null
        val colon = json.indexOf(':', k + key.length)
        if (colon < 0) return null
        val open = json.indexOf('"', colon + 1)
        if (open < 0) return null
        val sb = StringBuilder()
        var i = open + 1
        while (i < json.length) {
            val c = json[i]
            if (c == '\\' && i + 1 < json.length) {
                sb.append(json[i + 1])
                i += 2
            } else if (c == '"') {
                return sb.toString()
            } else {
                sb.append(c)
                i++
            }
        }
        return null
    }

    private fun extractArray(json: String, key: String): List<String>? {
        val k = json.indexOf(key)
        if (k < 0) return null
        val colon = json.indexOf(':', k + key.length)
        if (colon < 0) return null
        val open = json.indexOf('[', colon + 1)
        if (open < 0) return null
        val out = mutableListOf<String>()
        var i = open + 1
        while (i < json.length) {
            when (json[i]) {
                ']' -> return out
                '"' -> {
                    val sb = StringBuilder()
                    i++
                    while (i < json.length && json[i] != '"') {
                        if (json[i] == '\\' && i + 1 < json.length) {
                            sb.append(json[i + 1])
                            i += 2
                        } else {
                            sb.append(json[i])
                            i++
                        }
                    }
                    out.add(sb.toString())
                    i++ // past closing quote
                }
                else -> i++
            }
        }
        return null
    }
}
