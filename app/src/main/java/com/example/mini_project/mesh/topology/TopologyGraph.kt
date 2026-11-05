package com.example.mini_project.mesh.topology

import java.util.concurrent.ConcurrentHashMap

class TopologyGraph {

    // Adjacency list: NodeId -> Set of direct neighbor NodeIds
    private val adjacencyMap = ConcurrentHashMap<String, MutableSet<String>>()

    fun addNode(nodeId: String) {
        adjacencyMap.computeIfAbsent(nodeId) { ConcurrentHashMap.newKeySet() }
    }

    fun removeNode(nodeId: String) {
        adjacencyMap.remove(nodeId)
        // Remove from all neighbors' sets
        adjacencyMap.values.forEach { neighbors ->
            neighbors.remove(nodeId)
        }
    }

    fun addEdge(nodeA: String, nodeB: String) {
        if (nodeA == nodeB) return
        addNode(nodeA)
        addNode(nodeB)
        adjacencyMap[nodeA]?.add(nodeB)
        adjacencyMap[nodeB]?.add(nodeA)
    }

    fun removeEdge(nodeA: String, nodeB: String) {
        adjacencyMap[nodeA]?.remove(nodeB)
        adjacencyMap[nodeB]?.remove(nodeA)
    }

    fun getNeighbors(nodeId: String): Set<String> {
        return adjacencyMap[nodeId]?.toSet() ?: emptySet()
    }

    fun getAllNodes(): Set<String> {
        return adjacencyMap.keys.toSet()
    }

    fun getSnapshot(): Map<String, Set<String>> {
        return adjacencyMap.mapValues { it.value.toSet() }
    }

    fun clear() {
        adjacencyMap.clear()
    }

    fun updateFromDirectNeighbors(localNodeId: String, directNeighbors: Collection<String>) {
        addNode(localNodeId)
        val currentDirect = getNeighbors(localNodeId)

        // Remove neighbors no longer connected
        currentDirect.filter { it !in directNeighbors }.forEach { removeEdge(localNodeId, it) }

        // Add active direct neighbors
        directNeighbors.forEach { neighborId ->
            addEdge(localNodeId, neighborId)
        }
    }

    fun mergeExternalAdjacency(sourceNode: String, reportedNeighbors: Collection<String>) {
        updateExternalAdjacency(sourceNode, reportedNeighbors)
    }

    /**
     * Replaces the reported adjacency list for an external node.
     * Stale edges incident to [sourceNode] that are no longer in [reportedNeighbors]
     * are pruned so disconnected mesh paths don't linger indefinitely.
     * Direct edges to [localNodeId] are preserved as they are managed by local discovery.
     */
    fun updateExternalAdjacency(
        sourceNode: String,
        reportedNeighbors: Collection<String>,
        localNodeId: String? = null
    ) {
        addNode(sourceNode)
        val reportedSet = reportedNeighbors.toSet()
        val currentNeighbors = getNeighbors(sourceNode)

        currentNeighbors.forEach { oldNeighbor ->
            if (oldNeighbor !in reportedSet && (localNodeId == null || oldNeighbor != localNodeId)) {
                removeEdge(sourceNode, oldNeighbor)
            }
        }

        reportedSet.forEach { neighbor ->
            addEdge(sourceNode, neighbor)
        }
    }
}
