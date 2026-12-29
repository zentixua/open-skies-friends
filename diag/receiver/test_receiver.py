#!/usr/bin/env python3
"""python3 diag/receiver/test_receiver.py — the receiver's promises over real HTTP on 127.0.0.1."""
import contextlib
import gzip
import http.client
import io
import os
import socket
import tempfile
import threading
import time
import unittest

import receiver

S = "session-20261229-141500-client-ZentixUA-0123abcd"
KEY = "k"


class ReceiverTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.inbox = os.path.join(tmp.name, "inbox")
        self.log = io.StringIO()
        out = contextlib.redirect_stdout(self.log)
        out.__enter__()
        self.addCleanup(out.__exit__, None, None, None)
        self.store = receiver.Store(self.inbox, disk_free=0)
        self.server = receiver.Server(("127.0.0.1", 0), KEY.encode(), self.store)
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        threading.Thread(target=self.server.serve_forever, args=(0.02,), daemon=True).start()

    def ask(self, method, path, body=None, key=KEY, **headers):
        c = http.client.HTTPConnection(*self.server.server_address, timeout=10)
        c.request(method, path, body, {"X-Diag-Key": key, **{k.replace("_", "-"): str(v) for k, v in headers.items()}})
        r = c.getresponse()
        data = r.read()
        c.close()
        return r.status, r.headers, data

    def append(self, path, body, offset, session=S, **headers):
        return self.ask("POST", f"/session/{session}/{path}", body, X_Offset=offset, **headers)

    def file(self, *path):
        day = os.listdir(self.inbox)[0]
        with open(os.path.join(self.inbox, day, *path), "rb") as f:
            return f.read()

    def test_grows_from_the_confirmed_offset(self):
        self.assertEqual(self.append("frames.csv", b"one\n", 0)[0], 200)
        code, h, _ = self.append("frames.csv", gzip.compress(b"two\n"), 4, Content_Encoding="gzip")
        self.assertEqual((code, h["X-Size"]), (200, "8"))
        self.assertEqual(self.file(S, "frames.csv"), b"one\ntwo\n")
        code, h, _ = self.append("frames.csv", b"two\n", 4)       # sent twice: the answer was lost
        self.assertEqual((code, h["X-Size"]), (409, "8"))
        self.append("jfr/2026_a/1.jfr", b"x", 0)
        self.assertEqual(sorted(self.ask("GET", f"/session/{S}")[2].decode().split("\n")),
                         ["", "1 jfr/2026_a/1.jfr", "8 frames.csv"])

    def test_cut_upload_writes_nothing(self):
        self.append("a.log", b"12345", 0)
        with socket.create_connection(self.server.server_address) as s:
            s.sendall(f"POST /session/{S}/a.log HTTP/1.1\r\nX-Diag-Key: {KEY}\r\nX-Offset: 5\r\n"
                      "Content-Length: 100\r\n\r\nhalf".encode())
        time.sleep(0.2)
        self.assertEqual(self.file(S, "a.log"), b"12345")
        self.assertEqual(self.append("a.log", b"6", 5)[0], 200)

    def test_finished_takes_no_more(self):
        self.append("a.log", b"1", 0)
        self.assertEqual(self.ask("POST", f"/finish/{S}")[0], 200)
        self.assertEqual(self.ask("POST", f"/finish/{S}")[0], 200)
        self.assertEqual(self.append("a.log", b"2", 1)[0], 410)
        self.assertEqual(self.ask("GET", f"/session/{S}")[0], 410)

    def test_names(self):
        for path in ("../x", "a/../../x", ".receiver", "a/.b", "finished", "a//b", "/etc/x", "a%2e%2e/x", "a\\b", "x" * 130,
                     "a/b/c/d/e/f/g"):
            self.assertEqual(self.append(path, b"1", 0)[0], 400, path)
        for name in ("x", "session-1", S + ".zip", "session-20261229-141500-client-a.b-0123abcd"):
            self.assertEqual(self.append("a.log", b"1", 0, session=name)[0], 400, name)
        self.assertEqual(os.listdir(self.inbox), [])
        self.append("a", b"1", 0)
        self.assertEqual(self.append("a/b", b"1", 0)[0], 400)     # a is a file

    def test_nothing_is_read_or_deleted(self):
        self.append("a.log", b"1", 0)
        for method in ("GET", "PUT", "DELETE"):
            self.assertIn(self.ask(method, f"/session/{S}/a.log")[0], (400, 501))
        self.assertEqual(self.file(S, "a.log"), b"1")

    def test_key_and_clock(self):
        self.assertEqual(self.ask("GET", "/time", key="wrong")[0], 403)
        code, h, _ = self.ask("GET", "/time")
        self.assertEqual(code, 204)
        self.assertLess(abs(int(h["X-Time-Ms"]) - time.time() * 1000), 1000)

    def test_zip_of_1_0_2(self):
        name = "ZentixUA-session-20261229-141500-client.zip"
        self.assertEqual(self.ask("PUT", f"/upload/{name}", b"first")[0], 201)
        self.assertEqual(self.ask("PUT", f"/upload/{name}", b"second")[0], 201)
        self.assertEqual(self.file(name), b"first")
        self.assertEqual(self.file(name[:-4] + ".1.zip"), b"second")
        self.assertEqual(self.ask("PUT", "/upload/..zip/a.zip", b"x")[0], 400)
        self.assertEqual(self.ask("PUT", f"/upload/{name}", b"", Content_Length=3 << 30)[0], 413)

    def test_limits(self):
        self.assertEqual(self.append("a", b"", 0, Content_Length=5 << 20)[0], 413)
        bomb = gzip.compress(bytes(receiver.PIECE + 1))
        self.assertEqual(self.append("a", bomb, 0, Content_Encoding="gzip")[0], 413)
        self.store.session_bytes = 10
        self.assertEqual(self.append("a", b"12345678", 0)[0], 200)
        self.assertEqual(self.append("a", b"12345678", 8)[0], 413)
        self.store.total = 1
        self.assertEqual(self.append("b", b"1", 0)[0], 507)

    def test_only_old_sessions_of_ours_make_room(self):
        old, new = S, S.replace("0123abcd", "0123abce")
        self.append("a", b"1234", 0, session=old)
        self.append("a", b"1234", 0, session=new)
        self.ask("PUT", "/upload/x.zip", b"1234")
        day = os.path.join(self.inbox, os.listdir(self.inbox)[0])
        os.mkdir(os.path.join(day, "by-hand"))
        long_ago = time.time() - 61 * 86400
        for f in (os.path.join(day, old, ".receiver"), os.path.join(day, "x.zip"), os.path.join(day, "by-hand")):
            os.utime(f, (long_ago, long_ago))
        self.store.total, self.store.checked = 13, 0
        self.assertEqual(self.append("b", b"12345", 0, session=new)[0], 200)
        self.assertEqual(sorted(os.listdir(day)), ["by-hand", new, "x.zip"])
        self.store.checked = 0
        self.assertEqual(self.append("b", b"12345", 5, session=new)[0], 507)
        self.assertIn(new, os.listdir(day))

    def test_log_holds_no_full_address(self):
        self.append("a", b"1", 0)
        self.ask("GET", "/nothing")
        self.assertIn("127.0.x.x refused", self.log.getvalue())
        self.assertNotIn("127.0.0.1", self.log.getvalue())

    def test_one_address_can_not_take_every_connection(self):
        held = [socket.create_connection(self.server.server_address) for _ in range(receiver.SENDER_CONNECTIONS)]
        time.sleep(0.3)
        with self.assertRaises(OSError):
            self.ask("GET", "/time")
        for s in held:
            s.close()
        time.sleep(0.3)
        self.assertEqual(self.ask("GET", "/time")[0], 204)


if __name__ == "__main__":
    unittest.main()
