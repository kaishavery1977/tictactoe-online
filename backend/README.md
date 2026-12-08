# Online backend — Tic Tac Toe 3D

Authoritative Python server (stdlib only, no `pip install`).

## Run locally (USB test)

```bash
python backend/server.py            # PORT=8000 by default
adb reverse tcp:8000 tcp:8000       # phone -> PC (debug only)
```

Then in the game: MULTIPLAYER -> CREATE ROOM -> share the 6-letter code.
A second phone (or the client below) joins with that code.

## Try the API with Python

```python
import urllib.request, json
base = "http://127.0.0.1:8000"

def call(path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + path, data=data,
                                 headers={"Content-Type": "application/json"})
    return json.loads(urllib.request.urlopen(req).read())

room = call("/rooms", {"name": "KAIS", "avatar": 2})
code, tok_x = room["state"]["code"], room["token"]

joined = call(f"/rooms/{code}/join", {"name": "BOT", "avatar": 3})
tok_o = joined["token"]

call(f"/rooms/{code}/move", {"token": tok_x, "cell": 4})   # X takes centre
state = call(f"/rooms/{code}?token={tok_o}&wait=1&since=1")  # long-poll
print(code, state["cells"], state["turn"])
```

Tokens are the only authority over a seat — keep them secret. Spectators
join via `POST /rooms/{code}/spectate` and are read-only (`403` on any
move/vote/profile attempt). See the main README for the full endpoint table.

## Run the tests

```bash
python backend/test_server.py   # boots a scratch server, tests moves/cheat-rejection/forfeit
```

## Deploy (any Python host)

Set `PORT` (Render/Railway/Fly inject it). Example Render: Build
`pip install -r backend/requirements.txt` (intentionally empty), Start
`python backend/server.py`. This repo's `render.yaml` does exactly that and
auto-deploys on every push to `main`.

Point the game at your host's URL: in the app it is the online URL setting
(default in `SettingsStore.java`: `https://tictactoe-online-3t9c.onrender.com`).
