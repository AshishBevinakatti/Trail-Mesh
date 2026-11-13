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
     * Called when MY direct link to a peer dies (beacon timeout, GATT drop),
     * but the node may still be alive elsewhere in the mesh (e.g. learned via
     * gossip). Removes only the local edge so relay paths through other
     * neighbors survive, then re-runs pending traffic (relay fallback inside
     * the forwarder picks alternate next hops).
     */
    fun onDirectLinkLost(peerId: String) {
        Log.w(TAG, "[RECOVERY] Direct link to $peerId lost. Keeping rest of topology...")

        // 1. Drop only my edge — gossip-learned edges via others stay intact
        graph.removeEdge(localNodeId, peerId)

        // 2. Invalidate routes traversing the dead link
        routeRepository.invalidateRoutesThrough(peerId)

        // 3. Retry everything pending: BFS now routes around the dead link.
        // Deduplicate because QUEUED messages are returned by both queries;
        // sending the same message twice creates an ACK/duplicate storm.
        val pendingMessages = (messageRepository.getQueuedMessages() +
            messageRepository.getPendingRetryMessages())
            .distinctBy { it.messageId }
        for (message in pendingMessages) {
            if (message.status == MessageStatus.DELIVERED || message.status == MessageStatus.FAILED) continue
            val alternateRoute = BfsRouter.findShortestRoute(graph, localNodeId, message.destinationId)
            if (alternateRoute != null) {
                Log.i(TAG, "[RECOVERY] Rerouting ${message.messageId} to ${message.destinationId}: ${alternateRoute.path.joinToString(" -> ")}")
                routeRepository.saveRoute(alternateRoute)
                onRouteRecovered?.invoke(alternateRoute)
                messageForwarder.sendOutgoingMessage(message) { status ->
                    Log.d(TAG, "[RECOVERY] Message ${message.messageId} rerouted: $status")
                }
            } else {
                Log.d(TAG, "[RECOVERY] No route to ${message.destinationId} after link loss. Retaining in QUEUED.")
                onRouteBroken?.invoke(localNodeId, message.destinationId)
            }
        }
        messageForwarder.flushRelayQueue()
    }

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
        val pendingMessages = (messageRepository.getQueuedMessages() +
            messageRepository.getPendingRetryMessages())
            .distinctBy { it.messageId }

        for (message in pendingMessages) {
            if (message.status == MessageStatus.DELIVERED || message.status == MessageStatus.FAILED) continue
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
        messageForwarder.flushRelayQueue()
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
        messageForwarder.flushRelayQueue()
    }
}
