package com.example.mini_project.domain.model

data class Route(
    val source: String,
    val destination: String,
    val path: List<String>, // [source, relay1, relay2, ..., destination]
    val hopCount: Int = if (path.size > 1) path.size - 1 else 0,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + ROUTE_TTL_MILLIS,
    val isValid: Boolean = true
) {
    companion object {
        const val ROUTE_TTL_MILLIS = 60_000L // 60 seconds route freshness

        fun direct(source: String, destination: String): Route {
            return Route(
                source = source,
                destination = destination,
                path = listOf(source, destination),
                hopCount = 1
            )
        }
    }

    val isDirect: Boolean
        get() = hopCount == 1

    val isExpired: Boolean
        get() = System.currentTimeMillis() > expiresAt

    fun nextHopAfter(nodeId: String): String? {
        val index = path.indexOf(nodeId)
        return if (index != -1 && index + 1 < path.size) {
            path[index + 1]
        } else {
            null
        }
    }
}
