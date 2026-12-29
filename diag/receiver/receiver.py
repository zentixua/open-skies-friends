#!/usr/bin/env python3
"""Receiver of Open Skies Diagnostics: takes the recordings of game runs while they grow. Standard library only.

  receiver.py [--port 25580] [--inbox ~/diag-inbox] [--key-file ~/diag-receiver/key]

The port is open to the internet and the key is public (it lies in the pack's config), so nothing can be read, changed
or deleted through it: files only grow, names are strict, every amount has a limit. Requests carry X-Diag-Key; every
answer carries X-Time-Ms, this machine's clock in UTC milliseconds.

  GET  /time                    204: only the clock
  GET  /session/<name>          200: one line "<size> <path>" per file received; 410: the session is finished
  POST /session/<name>/<path>   X-Offset: the file's size here; the body (Content-Encoding: gzip or none) is appended
                                whole or not at all. 200; 409 when the offset is not the size (X-Size tells it)
  POST /finish/<name>           200: the session takes nothing more
  PUT  /upload/<name>.zip       201: a whole recording, as version 1.0.2 sends it

A session is a plain folder <inbox>/<day of its first byte>/<name>/. When the inbox is full, the oldest sessions of
at least KEEP_DAYS go; only folders this program made (they hold .receiver) are ever removed.
"""
import argparse
import collections
import contextlib
import datetime
import hmac
import http.server
import os
import re
import shutil
import threading
import time
import zlib

GIB = 1 << 30
PIECE = 4 << 20             # one appended piece, as sent and as unpacked
ZIP_MAX = 2 * GIB
SESSION_BYTES = 12 * GIB    # a server run of several days
SESSION_FILES = 20_000      # 24 hours of pictures every 5 s
SENDER_DAY = 24 * GIB       # one address in 24 hours
TOTAL = 100 * GIB           # the whole inbox
DISK_FREE = 100 * GIB       # always left on the disk
KEEP_DAYS = 60
CONNECTIONS, SENDER_CONNECTIONS = 48, 12
UPLOADS, ZIPS, SENDER_UPLOADS = 8, 4, 2        # bodies read at once
IDLE_S = 60
SLOWEST = 16 << 10          # bytes a second: a body that trickles in slower is dropped
# What a new session and a new file count against the sender's day, so that empty ones can't be made without end
SESSION_COST, FILE_COST = 16 << 20, 64 << 10

ZIP = re.compile(r"/upload/([A-Za-z0-9._-]{1,120}\.zip)", re.A)
SESSION = r"(session-\d{8}-\d{6}-(?:client|server)(?:-[A-Za-z0-9_]{1,16})?(?:-[0-9a-f]{8})?)"
LIST = re.compile("/session/" + SESSION, re.A)
FINISH = re.compile("/finish/" + SESSION, re.A)
# A path's parts never start with a dot: no "..", and .receiver stays ours
FILE = re.compile("/session/" + SESSION + r"/((?:[A-Za-z0-9_][A-Za-z0-9._+-]{0,119}/){0,5}[A-Za-z0-9_][A-Za-z0-9._+-]{0,119})", re.A)
MARK, FINISHED = ".receiver", "finished"


class Refused(Exception):
    def __init__(self, code, why, **headers):
        super().__init__(why)
        self.code, self.headers = code, headers


def log(text):
    print(datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"), text, flush=True)


def tree_size(folder):
    total = files = 0
    for d, _, names in os.walk(folder):
        for n in names:
            try:
                total += os.lstat(os.path.join(d, n)).st_size
                files += 1
            except OSError:
                pass
    return total, files


class Session:
    def __init__(self, folder):
        self.folder, self.lock = folder, threading.Lock()
        self.bytes, self.files = tree_size(folder)


class Store:
    """The inbox and its limits. One lock guards the counters; each session has its own for its files."""

    def __init__(self, inbox, total=TOTAL, disk_free=DISK_FREE, session_bytes=SESSION_BYTES):
        self.inbox, self.total, self.disk_free, self.session_bytes = inbox, total, disk_free, session_bytes
        os.makedirs(inbox, exist_ok=True)
        self.lock = threading.Lock()
        self.sessions = {}
        self.senders = collections.defaultdict(collections.deque)
        self.used = 0
        self.checked = 0.0

    def day(self):
        d = os.path.join(self.inbox, datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d"))
        os.makedirs(d, exist_ok=True)
        return d

    def folders(self):
        """Every session folder of this program with the time of its last byte."""
        out = []
        for day in os.listdir(self.inbox):
            if re.fullmatch(r"\d{4}-\d\d-\d\d", day):
                for name in os.listdir(os.path.join(self.inbox, day)):
                    mark = os.path.join(self.inbox, day, name, MARK)
                    if os.path.isfile(mark):
                        out.append((os.path.getmtime(mark), os.path.dirname(mark)))
        return sorted(out)

    def session(self, name, create):
        with self.lock:
            s = self.sessions.get(name)
            if s and os.path.isdir(s.folder):
                return s
            folder = next((f for _, f in self.folders() if os.path.basename(f) == name), None)
            if folder is None:
                if not create:
                    return None
                folder = os.path.join(self.day(), name)
                os.mkdir(folder)
                with open(os.path.join(folder, MARK), "w"):
                    pass
                log(f"new {name}")
            if len(self.sessions) > 1000:
                self.sessions.clear()
            s = self.sessions[name] = Session(folder)
            return s

    def admit(self, sender, size, cost=0):
        """Counts size bytes for the inbox and size + cost for the sender's day, or refuses them."""
        now = time.time()
        with self.lock:
            if now - self.checked > 3600 or self.used + size > self.total:
                if now - self.checked > 60:
                    self.checked = now
                    self.clean(size)
            if self.used + size > self.total or shutil.disk_usage(self.inbox).free - size < self.disk_free:
                raise Refused(507, "the inbox is full")
            sent = self.senders[sender]
            while sent and sent[0][0] < now - 86400:
                sent.popleft()
            if sum(n for _, n in sent) + size + cost > SENDER_DAY:
                raise Refused(429, "too much from this address today")
            # one entry a minute is exact enough and keeps the list short
            if sent and sent[-1][0] > now - 60:
                sent[-1] = (sent[-1][0], sent[-1][1] + size + cost)
            else:
                sent.append((now, size + cost))
            self.used += size

    def clean(self, need):
        self.senders = collections.defaultdict(collections.deque,
                                               {k: v for k, v in self.senders.items() if v and v[-1][0] > time.time() - 86400})
        self.used = tree_size(self.inbox)[0]
        for last, folder in self.folders():
            short = shutil.disk_usage(self.inbox).free - need < self.disk_free
            if (self.used + need <= self.total and not short) or last > time.time() - KEEP_DAYS * 86400:
                break
            size = tree_size(folder)[0]
            shutil.rmtree(folder)
            self.sessions.pop(os.path.basename(folder), None)
            self.used -= size
            log(f"removed {os.path.basename(folder)}, {size >> 20} MB, last written {int((time.time() - last) / 86400)} days ago")


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version, sys_version = "osdiag", ""
    timeout = IDLE_S

    def log_message(self, format, *args):  # noqa: A002
        pass

    def sender(self):
        """An address without its end: enough to tell two senders apart in the log."""
        a = self.client_address[0]
        return ".".join(a.split(".")[:2] + ["x", "x"]) if "." in a else a[:7] + "::x"

    def answer(self, code, body=b"", **headers):
        self.send_response(code)
        self.send_header("X-Time-Ms", str(time.time_ns() // 1_000_000))
        if code != 204:
            self.send_header("Content-Length", str(len(body)))
        for k, v in headers.items():
            self.send_header(k.replace("_", "-"), str(v))
        self.end_headers()
        self.wfile.write(body)

    def handle_request(self, routes):
        self.unread = self.headers.get("Content-Length", "0") != "0" or "Transfer-Encoding" in self.headers
        try:
            given = self.headers.get("X-Diag-Key", "").encode("utf-8", "replace")
            if not hmac.compare_digest(given, self.server.key):
                raise Refused(403, "wrong key")
            for pattern, action in routes:
                m = pattern.fullmatch(self.path)
                if m:
                    return action(self, *m.groups())
            raise Refused(400, "no such name")
        except Refused as e:
            if e.code not in (409, 410):
                log(f"{self.sender()} refused: {e.code} {e}")
            if self.unread:
                self.close_connection = True   # the body stays unread: the connection can't be used again
                e.headers["Connection"] = "close"
            self.answer(e.code, **e.headers)
        except (TimeoutError, ConnectionError):
            self.close_connection = True       # cut in the middle: nothing was written
        except OSError as e:
            log(f"{self.sender()} failed: {type(e).__name__} {e.errno}")
            self.close_connection = True
            self.answer(500, Connection="close")

    def length(self, limit):
        n = self.headers.get("Content-Length", "")
        if not re.fullmatch(r"\d{1,12}", n, re.A) or "Transfer-Encoding" in self.headers:
            raise Refused(411, "no length")
        if int(n) > limit:
            raise Refused(413, "too large")
        return int(n)

    def body(self, n):
        """The n bytes of the body in pieces; a sender that stops or trickles is cut off."""
        deadline = time.monotonic() + IDLE_S + n / SLOWEST
        while n:
            b = self.rfile.read1(min(n, 1 << 16))
            if not b or time.monotonic() > deadline:
                raise ConnectionError
            n -= len(b)
            yield b
        self.unread = False

    def clock(self):
        self.answer(204)

    def sizes(self, name):
        s = self.server.store.session(name, create=False)
        lines = []
        if s:
            with s.lock:
                if os.path.exists(os.path.join(s.folder, FINISHED)):
                    raise Refused(410, "finished")
                for d, _, names in os.walk(s.folder):
                    for n in names:
                        if n != MARK:
                            p = os.path.join(d, n)
                            lines.append(f"{os.path.getsize(p)} {os.path.relpath(p, s.folder).replace(os.sep, '/')}\n")
        self.answer(200, "".join(lines).encode())

    def append(self, name, path):
        n = self.length(PIECE)
        offset = self.headers.get("X-Offset", "")
        if not re.fullmatch(r"\d{1,12}", offset, re.A):
            raise Refused(400, "no offset")
        if path == FINISHED:
            raise Refused(400, "no such name")
        with self.server.uploads.of(self.client_address[0]):
            body = b"".join(self.body(n))
        if self.headers.get("Content-Encoding") == "gzip":
            z = zlib.decompressobj(31)
            try:
                body = z.decompress(body, PIECE)
            except zlib.error:
                raise Refused(400, "broken gzip") from None
            if not z.eof:
                raise Refused(413 if z.unconsumed_tail else 400, "gzip too large or cut")
        store = self.server.store
        sender = self.client_address[0]
        s = store.session(name, create=False)
        if s is None:
            store.admit(sender, 0, SESSION_COST)
            s = store.session(name, create=True)
        with s.lock:
            if os.path.exists(os.path.join(s.folder, FINISHED)):
                raise Refused(410, "finished")
            file = os.path.join(s.folder, *path.split("/"))
            new = not os.path.exists(file)
            size = 0 if new else os.path.getsize(file)
            if size != int(offset):
                raise Refused(409, "offset", X_Size=size)
            if s.bytes + len(body) > store.session_bytes or s.files + new > SESSION_FILES:
                raise Refused(413, f"{name} is at its limit")
            store.admit(sender, len(body), FILE_COST if new else 0)
            try:
                os.makedirs(os.path.dirname(file), exist_ok=True)
                with open(file, "ab") as f:
                    f.write(body)
            except (FileExistsError, IsADirectoryError, NotADirectoryError):
                raise Refused(400, "a file and a folder of one name") from None
            except OSError:
                if os.path.isfile(file):
                    os.truncate(file, size)    # whole or not at all
                raise
            os.utime(os.path.join(s.folder, MARK))
            s.bytes += len(body)
            s.files += new
        self.answer(200, X_Size=size + len(body))

    def finish_session(self, name):
        if self.length(0) == 0:
            s = self.server.store.session(name, create=False)
            if s is None:
                raise Refused(404, "no such session")
            with s.lock:
                file = os.path.join(s.folder, FINISHED)
                if not os.path.exists(file):
                    with open(file, "w") as f:
                        f.write(f"{time.time_ns() // 1_000_000}\n")
                    log(f"finished {name}: {s.files} files, {s.bytes >> 20} MB")
            self.answer(200)

    def zip(self, name):
        n = self.length(ZIP_MAX)
        store = self.server.store
        store.admit(self.client_address[0], n)
        target = os.path.join(store.day(), name)
        part = f"{target}.{threading.get_ident()}.part"
        try:
            with self.server.zips.of(self.client_address[0]), open(part, "xb") as f:
                for b in self.body(n):
                    f.write(b)
            for i in range(100):               # an upload never replaces what is here
                try:
                    os.link(part, target if i == 0 else f"{target[:-4]}.{i}.zip")
                    break
                except FileExistsError:
                    continue
        finally:
            if os.path.exists(part):
                os.remove(part)
        log(f"{self.sender()} {name}, {n >> 20} MB")
        self.answer(201)

    def do_GET(self):  # noqa: N802
        self.handle_request([(re.compile("/time"), Handler.clock), (LIST, Handler.sizes)])

    def do_POST(self):  # noqa: N802
        self.handle_request([(FILE, Handler.append), (FINISH, Handler.finish_session)])

    def do_PUT(self):  # noqa: N802
        self.handle_request([(ZIP, Handler.zip)])


class Uploads:
    """A few bodies at once, of one address only SENDER_UPLOADS; the rest is told to come back."""

    def __init__(self, n):
        self.n, self.busy, self.changed = n, collections.Counter(), threading.Condition()

    @contextlib.contextmanager
    def of(self, sender):
        with self.changed:
            if not self.changed.wait_for(
                    lambda: self.busy.total() < self.n and self.busy[sender] < SENDER_UPLOADS, timeout=10):
                raise Refused(503, "busy")
            self.busy[sender] += 1
        try:
            yield
        finally:
            with self.changed:
                self.busy[sender] -= 1
                self.busy += collections.Counter()   # drops zeros
                self.changed.notify_all()


class Server(http.server.ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, address, key, store):
        super().__init__(address, Handler)
        self.key, self.store = key, store
        self.uploads, self.zips = Uploads(UPLOADS), Uploads(ZIPS)
        self.open, self.open_lock = collections.Counter(), threading.Lock()

    def verify_request(self, request, client_address):
        with self.open_lock:
            if self.open.total() >= CONNECTIONS or self.open[client_address[0]] >= SENDER_CONNECTIONS:
                return False
            self.open[client_address[0]] += 1
            return True

    def process_request_thread(self, request, client_address):
        try:
            super().process_request_thread(request, client_address)
        finally:
            with self.open_lock:
                self.open[client_address[0]] -= 1
                self.open += collections.Counter()   # drops zeros

    def handle_error(self, request, client_address):
        log("connection failed")   # the default prints the full address


def main():
    home = os.path.expanduser("~")
    ap = argparse.ArgumentParser(description=(__doc__ or "").splitlines()[0])
    ap.add_argument("--bind", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=25580)
    ap.add_argument("--inbox", default=os.path.join(home, "diag-inbox"))
    ap.add_argument("--key-file", default=os.path.join(home, "diag-receiver", "key"))
    ap.add_argument("--disk-free-gib", type=int, default=DISK_FREE // GIB, help="always left free on the disk")
    a = ap.parse_args()
    with open(a.key_file, encoding="utf-8") as f:
        key = f.read().strip().encode()
    if not key:
        raise SystemExit("the key file is empty")
    server = Server((a.bind, a.port), key, Store(a.inbox, disk_free=a.disk_free_gib * GIB))
    log(f"listening on {a.port}, inbox {a.inbox}")
    server.serve_forever()


if __name__ == "__main__":
    main()
