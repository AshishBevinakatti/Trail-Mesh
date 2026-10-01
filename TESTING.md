# TrailMesh — Testing Strategy & Verification Guide

This document defines the testing strategy, automated test suites, and live multi-phone validation procedures.

---

## 1. Automated Test Levels

### 1.1 Unit Tests (Local JVM)
Run with `./gradlew testDebugUnitTest`.
Must execute in seconds without emulator or device hardware:
* **`BfsRouterTest`**:
  * Single-hop direct path resolution (`A → B`).
  * Multi-hop path resolution (`A → B → C → D`).
  * Unreachable node handling (returns null / empty route).
  * Cyclic graph handling (cycles must not cause infinite loops).
* **`RouteRecoveryTest`**:
  * Detection of failed intermediate node `C` (`A → B → C → D`).
  * Invalidation of cached route.
  * Re-computation of alternate route through `E` (`A → B → E → D`).
* **`PacketSerializationTest`**:
  * Header packing and unpacking roundtrips.
  * Checksum validation (detect corrupted bits).
  * TTL boundary tests (TTL=0 rejection).
* **`PrioritySchedulerTest`**:
  * Urgent SOS packet dispatched before older pending text or image packets.
  * Starvation checks for low-priority transfers.
* **`ImageChunkingTest`**:
  * Splitting byte array into deterministic sequence of chunks.
  * Missing chunk detection.
  * Reassembly and SHA-256 integrity validation.

---

## 2. Multi-Device Live Physical Testing

Testing requires 2 to 5 physical Android phones:

| Stage | Devices | Description | Success Criteria |
|-------|---------|-------------|------------------|
| **Stage 1: P2P Direct** | Phone A, Phone B | Phone A creates trek "Himalaya 2026". Phone B joins. | Phone B discovers Phone A over BLE; both show in Nearby Peers. Direct text sent from A arrives at B. |
| **Stage 2: 3-Node Relay** | Phone A, Phone B, Phone C | Position: A (0m), B (20m), C (40m) where A cannot see C. | Phone A sends text to C. B receives packet, decrements TTL, forwards to C. C receives text and sends End-to-End ACK back to A. |
| **Stage 3: Route Recovery** | Phone A, Phone B, Phone C, Phone D, Phone E | Path: A → B → C → D. Alternate: B → E → D. | Turn off Bluetooth on C. Next text from A detects C failure, invalidates route, discovers E, routes via A → B → E → D. |
| **Stage 4: Store & Forward** | Phone A, Phone B | Turn off Bluetooth on B. | A sends message to B. Status marks `QUEUED`. Turn Bluetooth on B back on. A automatically transmits and B acknowledges. |
| **Stage 5: SOS Broadcast** | Phone A, B, C, D | Trigger SOS on Phone A. | High-priority SOS alert immediately displayed with audible/haptic alarm across all reachable nodes. |
| **Stage 6: Image Transfer** | Phone A, Phone B | Attach sample JPEG. | Progress bar increments chunk by chunk. Full image renders on receiver once SHA-256 matches. |
