#!/usr/bin/env python3
"""Smoke tests for the authoritative backend (stdlib only).

Run:  python backend/test_server.py
Boots server.py on a scratch port with tiny cooldowns + a 2s forfeit
window, then exercises create/join/spectate/move, cheat rejection,
and the abandonment auto-forfeit.
"""
import json, os, subprocess, sys, time, unittest, urllib.request, urllib.error

PORT = 8137
BASE = f"http://127.0.0.1:{PORT}"


def call(path, body=None, expect=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data,
                                 headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            return r.status, json.loads(r.read())
    except urllib.error.HTTPError as e:
        if expect and e.code == expect:
            return e.code, json.loads(e.read())
        raise


class BackendTest(unittest.TestCase):
    proc = None

    @classmethod
    def setUpClass(cls):
        env = dict(os.environ, PORT=str(PORT), CREATE_COOLDOWN="0",
                   SPECTATE_COOLDOWN="0", JOIN_COOLDOWN="0",
                   FORFEIT_STALE="2", SNAPSHOT_EVERY="3600")
        cls.proc = subprocess.Popen(
            [sys.executable, os.path.join(os.path.dirname(__file__), "server.py")],
            env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        for _ in range(50):
            try:
                call("/health"); break
            except Exception:
                time.sleep(0.2)
        else:
            raise RuntimeError("server did not come up")

    @classmethod
    def tearDownClass(cls):
        if cls.proc: cls.proc.terminate()

    def make_room(self):
        _, r = call("/rooms", {"name": "KAIS", "avatar": 2})
        code, tokx = r["state"]["code"], r["token"]
        _, j = call(f"/rooms/{code}/join", {"name": "BOT", "avatar": 3})
        return code, tokx, j["token"]

    def test_health(self):
        s, h = call("/health")
        self.assertEqual(s, 200); self.assertTrue(h["ok"])

    def test_move_and_cheat_rejection(self):
        code, tokx, toko = self.make_room()
        s, st = call(f"/rooms/{code}/move", {"token": tokx, "cell": 4})
        self.assertEqual(st["cells"][4], 1); self.assertEqual(st["turn"], 2)
        # X tries to move twice in a row -> 403 not your turn
        s, _ = call(f"/rooms/{code}/move", {"token": tokx, "cell": 0}, expect=403)
        # O tries an occupied cell -> 409
        s, _ = call(f"/rooms/{code}/move", {"token": toko, "cell": 4}, expect=409)
        # bad token -> 403
        s, _ = call(f"/rooms/{code}/move", {"token": "deadbeef", "cell": 0}, expect=403)

    def test_spectator_is_read_only(self):
        code, tokx, toko = self.make_room()
        _, sp = call(f"/rooms/{code}/spectate", {})
        self.assertEqual(sp["role"], "S")
        s, _ = call(f"/rooms/{code}/move", {"token": sp["token"], "cell": 0}, expect=403)
        s, _ = call(f"/rooms/{code}/rematch", {"token": sp["token"]}, expect=403)
        s, _ = call(f"/rooms/{code}/profile", {"token": sp["token"], "name": "HAX"}, expect=403)
        s, st = call(f"/rooms/{code}?token={sp['token']}")
        self.assertEqual(st["spectators"], 1)

    def test_state_never_leaks_tokens(self):
        code, tokx, toko = self.make_room()
        _, st = call(f"/rooms/{code}?token={tokx}")
        raw = json.dumps(st)
        self.assertNotIn(tokx, raw); self.assertNotIn(toko, raw)
        self.assertNotIn("tokens", st)

    def test_long_poll_and_rematch(self):
        code, tokx, toko = self.make_room()
        call(f"/rooms/{code}/move", {"token": tokx, "cell": 0})
        call(f"/rooms/{code}/move", {"token": toko, "cell": 3})
        call(f"/rooms/{code}/move", {"token": tokx, "cell": 1})
        call(f"/rooms/{code}/move", {"token": toko, "cell": 4})
        _, st = call(f"/rooms/{code}/move", {"token": tokx, "cell": 2})
        self.assertEqual(st["status"], "finished"); self.assertEqual(st["winner"], 1)
        # one rematch vote is not enough
        _, st = call(f"/rooms/{code}/rematch", {"token": tokx})
        self.assertEqual(st["status"], "finished")
        _, st = call(f"/rooms/{code}/rematch", {"token": toko})
        self.assertEqual(st["status"], "playing"); self.assertEqual(st["cells"], [0] * 9)
        self.assertEqual(st["scoreX"], 1)  # scores survive the rematch

    def test_auto_forfeit_when_turn_holder_vanishes(self):
        code, tokx, toko = self.make_room()  # X to move, X never moves
        deadline = time.time() + 10
        st = None
        while time.time() < deadline:
            _, st = call(f"/rooms/{code}?token={toko}&wait=1&since=0")
            if st["status"] == "finished": break
            time.sleep(0.3)
        self.assertEqual(st["status"], "finished")
        self.assertEqual(st["winner"], 2)  # O wins by abandonment


if __name__ == "__main__":
    unittest.main(verbosity=2)
