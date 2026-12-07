# Decision Log

Decisions made by the project owner. Entries are never silently changed. A replaced decision is marked superseded and points to its replacement.

## 1. Server discovery uses a UDP responder plus the Client's port scan

- **Date:** 2026-12-06
- **Decision:** For issue #44, the Server answers a UDP discovery probe on `38472/udp`, and the Client also keeps an improved TCP port scan as a fallback. The matching Client changes are made in the Client repo.
- **Reason:** The Client could not find the Server with "Scan Local Network" and the user had to enter the IP and port by hand.
- **Status:** Decided

## 2. Excluded paths need Client support

- **Date:** 2026-12-06
- **Decision:** Issue #45 (excluded paths) is implemented in both the Server and the Client, so the Client shows and preserves a service's excludes.
- **Reason:** Without a Client field, saving a service from the Client would drop its excludes.
- **Status:** Decided

## 3. The example compose file keeps the Server on a bridge network

- **Date:** 2026-12-06
- **Decision:** `docker-compose.example.yml` keeps the Server on a bridge network, publishing `38471` and `38472/udp`. `network_mode: host` is documented as optional, for broadcast discovery when the Server runs on a port the Client does not try. The Client's example uses host networking instead.
- **Reason:** A Client on the host network finds the Server by scanning `38471`, so host networking for the Server adds little and would expose the API and the UDP responder on every host interface.
- **Status:** Decided
