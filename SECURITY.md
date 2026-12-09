# Security Policy

## Supported versions

Only the latest release on `main` is supported with security fixes.

| Version | Supported |
|---|---|
| v1.0.x (latest) | Yes |
| Older releases | No |

## Reporting a vulnerability

Please **do not** open a public issue for security vulnerabilities.

1. Go to the repository's **Security** tab → **Report a vulnerability**
   (GitHub Private Vulnerability Reporting), or
2. Open a minimal public issue asking to be contacted privately — without
   any exploit details.

Please include: affected component (app / backend endpoint), reproduction
steps, impact, and suggested fix if you have one.

## Scope notes for researchers

- The multiplayer backend is intentionally authoritative: move, rematch,
  profile and spectator restrictions are enforced server-side. Reports of
  ways to bypass turn order, move twice, play as a spectator, or leak
  another player's token are in scope.
- Room tokens are secrets. Any way to obtain another player's token
  (API responses, logs, snapshots) is in scope.
- Debug-signed APKs in releases are for testing; the release AAB is signed
  with the project's upload key. Do not report the well-known Android
  debug keystore password (`android`) in `build.sh` — it is public by design.

## Response target

Best-effort acknowledgement within a few days. Fixes land on `main` with a
new release; credit is given in the changelog unless you prefer anonymity.
