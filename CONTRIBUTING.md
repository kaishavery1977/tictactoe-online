# Contributing

Thanks for your interest in Tic Tac Toe 3D — Neon Future. This is a small,
dependency-free project: the Android app is plain Java + OpenGL ES 3.0 and
the backend is Python standard library only. Please keep changes in that
spirit — no new runtime dependencies without discussion in an issue first.

## Project layout

| Path | What it is |
|---|---|
| `src/com/neonfuture/tictactoe3d/` | Android app (Java) |
| `backend/` | Authoritative multiplayer server (Python stdlib) |
| `tests/` | JVM unit tests for the AI and pure helpers |
| `docs/` | Architecture, project report, browser demo, screenshots |
| `tools/` + `build.sh` / `make_aab.sh` | Raw-SDK build pipeline (no Gradle) |

See `docs/ARCHITECTURE.md` for the system design and `README.md` for the
full source map.

## Build the app

Requirements: JDK 17+ and Git Bash on Windows.

```bash
python tools/setup_sdk.py   # platform-35 + build-tools into .build/sdk (once)
./build.sh                  # signed debug APK -> TicTacToe3D-NeonFuture.apk
./make_aab.sh               # Play Store bundle (run build.sh first)
```

## Run the backend locally

```bash
python backend/server.py    # PORT env var, default 8000
adb reverse tcp:8000 tcp:8000
```

## Run the tests (please run these before opening a PR)

```bash
# Backend (needs Python 3.12)
python backend/test_server.py

# AI + helper unit tests (needs a JDK, no test framework required)
javac -d .build/test-classes \
  src/com/neonfuture/tictactoe3d/TicTacToeAI.java \
  src/com/neonfuture/tictactoe3d/TicTacToeRules.java \
  src/com/neonfuture/tictactoe3d/GameText.java \
  tests/TicTacToeAITest.java tests/GameTextTest.java
java -cp .build/test-classes com.neonfuture.tictactoe3d.TicTacToeAITest
java -cp .build/test-classes com.neonfuture.tictactoe3d.GameTextTest
```

CI runs the backend tests, the Java unit tests, and a full Android compile
check on every push/PR. `main` is branch-protected: force pushes and
deletion are disabled, and the `backend` status check is required.

## Making changes

1. Open an issue first for anything larger than a small fix — especially
   changes to `backend/server.py` (protocol) or the build scripts.
2. Keep the app dependency-free; prefer extracting pure logic into
   Android-free helpers (`TicTacToeRules`, `GameText`) so it stays testable.
3. Match the existing style: 4-space indents, no unrelated reformatting.
4. Never commit secrets, keystores, tokens or build outputs — they are
   git-ignored; double-check `git status` before committing.
5. Update `CHANGELOG.md` and the README source map when behaviour or files
   change.

## Reporting bugs

Use the bug report template and include: device model, Android version,
game mode, steps to reproduce — and for online bugs, whether it also happens
against a locally-run backend.
