# TrailMesh — Project Wiki

Welcome to the technical wiki for **TrailMesh**, an Android/Kotlin application designed to support communication between trekkers when normal cellular or internet connectivity is unavailable. Nearby phones discover one another over Bluetooth Low Energy (BLE); the mesh-routing logic can pass messages through intermediate phones; local storage retains application records.

> **Code snapshot used for this wiki:** repository `main` at commit `b1f9d7caed440c6bd39928cb190c8972e9554860` (`chore(release): prepare TrailMesh v1.9.0`, 22 November 2026). The line links below are pinned to that source snapshot so the review references remain stable.

## Approved engine allocation

This wiki follows the four-engine allocation supplied in the team's engine register. It does **not** reuse the earlier provisional five-module grouping.

| Engine | Approved name | Main responsibility |
|---|---|---|
| E1 | Operating System and Computer Networking | Schedules scan/receive/forward/store work; prioritizes SOS and media traffic; manages queues, buffers, timeouts, retries and radio/resource use. |
| E2 | Data Structures & Routing Engine | Maintains peer topology, discovers paths, selects next hops, suppresses duplicates and recalculates routes after failures. |
| E3 | DBMS Engine — Local Persistence & Data Integrity | Persists records and transfer state; maintains consistency, message status and retrieval after restart. |
| E4 | Mobile Application & User Interface Engine | Owns user flows, chat/SOS controls, notifications, route/status presentation and user-facing error handling. |

Student names, SRN/USN and owner allocation are intentionally omitted. Keep those in the approved team register.

## Wiki pages

- [[Project Overview]]
- [[System Architecture]]
- [[E1 — Operating System and Computer Networking]]
- [[E2 — Data Structures and Routing]]
- [[E3 — DBMS: Local Persistence and Data Integrity]]
- [[E4 — Mobile Application and User Interface]]
- [[Message and Packet Flow]]
- [[Build, Testing and Verification]]
- [[Known Issues and Design Checks]]
- [[Code Review Quick Index]]

## How to use these pages in a faculty code review

1. Open the page for the engine being discussed.
2. Follow the linked file path to GitHub.
3. Open the named class or function at the listed line anchor.
4. Explain the responsibility of that code in your own words.
5. Open the associated test file to show what behaviour is covered. A test file existing is not proof that it passed; run the test before claiming a successful result.

Repository: https://github.com/AshishBevinakatti/Mini-project
