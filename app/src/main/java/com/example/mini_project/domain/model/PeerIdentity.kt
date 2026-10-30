package com.example.mini_project.domain.model

import java.util.Locale

/**
 * Normalizes peer identifiers across BLE padding/case differences and resolves
 * legacy IDs to a known peer. Prefix fallback is only allowed when it is
 * unambiguous so two similarly named hikers are never merged accidentally.
 */
object PeerIdentity {

    fun normalize(id: String): String = id.trim().uppercase(Locale.ROOT)

    fun resolve(rawId: String, peers: Collection<Peer>): String {
        val trimmed = rawId.trim()
        if (trimmed.isBlank()) return ""

        val normalized = normalize(trimmed)

        peers.firstOrNull { normalize(it.peerId) == normalized }
            ?.let { return it.peerId.trim() }

        peers.firstOrNull {
            it.bluetoothAddress?.trim()?.equals(trimmed, ignoreCase = true) == true
        }?.let { return it.peerId.trim() }

        val prefixMatches = peers
            .filter {
                val candidate = normalize(it.peerId)
                candidate.isNotBlank() &&
                    (candidate.startsWith(normalized) || normalized.startsWith(candidate))
            }
            .distinctBy { normalize(it.peerId) }

        return if (prefixMatches.size == 1) {
            prefixMatches.first().peerId.trim()
        } else {
            trimmed
        }
    }
}
