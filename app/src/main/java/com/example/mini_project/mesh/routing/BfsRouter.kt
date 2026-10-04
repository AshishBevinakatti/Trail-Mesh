package com.example.mini_project.mesh.routing

import com.example.mini_project.domain.model.Route
import com.example.mini_project.mesh.topology.TopologyGraph
import java.util.ArrayDeque

object BfsRouter {

    fun findShortestRoute(
        graph: TopologyGraph,
        source: String,
        destination: String,
        ignoreFirstHopTo: String? = null
    ): Route? {
        if (source.isBlank() || destination.isBlank()) return null

        // Trivial case: source is destination
        if (source == destination) {
            return Route(
                source = source,
                destination = destination,
                path = listOf(source),
                hopCount = 0
            )
        }

        // Direct edge optimization (skipped when the caller distrusts it)
        val directNeighbors = graph.getNeighbors(source)
        val directIgnored = ignoreFirstHopTo != null &&
            directNeighbors.any { it.equals(ignoreFirstHopTo, ignoreCase = true) } &&
            destination.equals(ignoreFirstHopTo, ignoreCase = true)
        if (!directIgnored && destination in directNeighbors) {
            return Route.direct(source, destination)
        }

        // Breadth-First Search (BFS) for minimum-hop path
        val queue = ArrayDeque<String>()
        val visited = HashSet<String>()
        val predecessorMap = HashMap<String, String>()

        queue.add(source)
        visited.add(source)

        var destinationReached = false

        while (queue.isNotEmpty()) {
            val current = queue.poll() ?: break

            if (current == destination) {
                destinationReached = true
                break
            }

            val neighbors = graph.getNeighbors(current)
            for (neighbor in neighbors) {
                // Stale-direct trap: the source may still list a far peer heard
                // via beacons (beacon range > GATT range). Skipping that first
                // hop forces discovery of a real relay path (e.g. A->B->C).
                if (current == source && ignoreFirstHopTo != null &&
                    neighbor.equals(ignoreFirstHopTo, ignoreCase = true)
                ) continue
                if (neighbor !in visited) {
                    visited.add(neighbor)
                    predecessorMap[neighbor] = current
                    queue.add(neighbor)

                    if (neighbor == destination) {
                        destinationReached = true
                        break
                    }
                }
            }
            if (destinationReached) break
        }

        if (!destinationReached) {
            return null // Destination is unreachable in current graph
        }

        // Reconstruct path from predecessor map
        val path = mutableListOf<String>()
        var curr: String? = destination
        while (curr != null) {
            path.add(curr)
            curr = predecessorMap[curr]
        }
        path.reverse()

        // Sanity check: path must begin with source and end with destination
        if (path.firstOrNull() != source || path.lastOrNull() != destination) {
            return null
        }

        return Route(
            source = source,
            destination = destination,
            path = path,
            hopCount = path.size - 1
        )
    }
}
