package com.example.mini_project.mesh.recovery

import android.util.Log
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.Route
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph

class RouteRecoveryEngine(
    val localNodeId: String,
    val graph: TopologyGraph,
    val routeRepository: RouteRepository,
    val messageRepository: MessageRepository,
    val messageForwarder: MessageForwarder
) {
    companion object {
        private const val TAG = "RouteRecoveryEngine"
    }

    var onRouteRecovered: ((Route) -> Unit)? = null
    var onRouteBroken: ((String, String) -> Unit)? = null

    /**
     * Called when a node disappears, link drops, or heartbeat times out.
     */
    fun onNodeLost(lostNodeId: String) {
        Log.w(TAG, "[RECOVERY] Node $lostNodeId disconnected/lost. Starting route recovery...")

        // 1. Remove node and all its edges from topology graph
        graph.removeNode(lostNodeId)

        // 2. Invalidate all routes traversing lost node in database
        routeRepository.invalidateRoutesThrough(lostNodeId)

        // 3. Scan pending and queued messages that may have been relying on lost node
        val pendingMessages = messageRepository.getQueuedMessages() +
                messageRepository.getPendingRetryMessages()

        for (message in pendingMessages) {
            val destination = message.destinationId
            if (destination == lostNodeId) {
                Log.d(TAG, "[RECOVERY] Message ${message.messageId} destination is lost node. Leaving in QUEUED.")
                continue
            }

            // 4. Re-run BFS route discovery on the updated topology
            val alternateRoute = BfsRouter.findShortestRoute(graph, localNodeId, destination)
            if (alternateRoute != null) {
                Log.i(TAG, "[RECOVERY] Found alternate route to $destination: ${alternateRoute.path.joinToString(" -> ")}")
                routeRepository.saveRoute(alternateRoute)
                onRouteRecovered?.invoke(alternateRoute)

                // 5. Attempt immediate forwarding along the recovered path
                messageForwarder.sendOutgoingMessage(message) { status ->
                    Log.d(TAG, "[RECOVERY] Message ${message.messageId} forwarding along alternate route: $status")
                }
            } else {
                Log.d(TAG, "[RECOVERY] No alternate route currently found for $destination. Retaining in QUEUED.")
                onRouteBroken?.invoke(localNodeId, destination)
            }
        }
    }

    /**
     * Called when a new peer connects or edge is established.
     * Checks if any queued messages now have a valid route to destination.
     */
    fun onNodeConnected(connectedNodeId: String) {
        Log.d(TAG, "[RECOVERY] Node $connectedNodeId connected. Checking queued traffic...")
        graph.addEdge(localNodeId, connectedNodeId)

        val queuedMessages = messageRepository.getQueuedMessages()
        for (message in queuedMessages) {
            val route = BfsRouter.findShortestRoute(graph, localNodeId, message.destinationId)
            if (route != null) {
                Log.i(TAG, "[RECOVERY] Recovered route to ${message.destinationId} via new node $connectedNodeId")
                routeRepository.saveRoute(route)
                onRouteRecovered?.invoke(route)
                messageForwarder.sendOutgoingMessage(message) { status ->
                    Log.d(TAG, "[RECOVERY] Dispatched queued message ${message.messageId}: $status")
                }
            }
        }
    }
}
