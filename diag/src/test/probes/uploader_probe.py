"""Runs the real Uploader (built jar) against a fake game dir and a local PUT receiver.
Shows: an Uploader that does not finish (killed by PC shutdown / Prism closing, or a game started) never counts an
attempt, so the session is never given up and new sessions pile up behind it.
usage: python3 -I uploader_probe.py <osdiag jar> <work dir>"""
import fcntl, http.server, os, shutil, signal, subprocess, sys, threading, time

jar, work = sys.argv[1], sys.argv[2]
shutil.rmtree(work, ignore_errors=True)
base = os.path.join(work, "osdiag")

class H(http.server.BaseHTTPRequestHandler):
    def do_PUT(self):
        n = int(self.headers["Content-Length"]); left = n
        while left:
            b = self.rfile.read(min(left, 65536))
            if not b: return
            left -= len(b)
        self.send_response(200); self.end_headers()
    def log_message(self, *a): pass

srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), H)
threading.Thread(target=srv.serve_forever, daemon=True).start()
url = "http://127.0.0.1:%d" % srv.server_address[1]

def session(name):
    d = os.path.join(base, name); os.makedirs(d)
    open(os.path.join(d, "info.txt"), "w").write("start_utc_ms=0\n")
    with open(os.path.join(d, "recording.jfr"), "wb") as f: f.write(os.urandom(12 << 20))  # 12 MB, incompressible
    open(os.path.join(d, "closed"), "w").write("x")

def run_uploader(kill_after=None, game_starts_after=None):
    # gamePid 0: the game is already gone; 1024 KiB/s as shipped
    p = subprocess.Popen(["java", "-cp", jar, "ua.zentix.osdiag.Uploader", work, url, "k", str(1 << 20), "3", "0", "none"],
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                         env={k: v for k, v in os.environ.items() if k not in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS")})
    lockf = None
    if game_starts_after is not None:
        time.sleep(game_starts_after)
        lockf = open(os.path.join(base, "game.lock"), "a")
        fcntl.lockf(lockf, fcntl.LOCK_EX | fcntl.LOCK_NB)   # same fcntl lock Java takes: "a game is running"
    if kill_after is not None:
        time.sleep(kill_after); p.send_signal(signal.SIGKILL)
    out = p.communicate()[0]
    if lockf: lockf.close()
    return out.strip()

def state():
    rows = []
    for n in sorted(os.listdir(base)):
        d = os.path.join(base, n)
        if os.path.isdir(d) and n.startswith("session-"):
            rows.append("%s %s" % (n, sorted(f for f in os.listdir(d) if f in ("uploaded", "given_up", "attempts", "recording.jfr"))))
    zips = [n for n in os.listdir(base) if n.endswith(".zip") or n.endswith(".part")]
    return rows, zips

for run in range(1, 6):
    session("session-2026112%d-000000-client" % run)  # one more finished game run each time
    if run % 2:
        out = run_uploader(kill_after=4)            # PC shut down / uploader killed 4 s into the upload
        how = "uploader killed after 4 s"
    else:
        out = run_uploader(game_starts_after=2)     # player relaunched: GameStarted
        how = "game started 2 s into the upload"
    rows, zips = state()
    print("game exit %d (%s): uploader said %r" % (run, how, out))
    for r in rows: print("   ", r)
    print("    zips:", zips)
