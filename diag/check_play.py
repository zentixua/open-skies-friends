#!/usr/bin/env python3
"""Plays with the built mod and proves its delivery: a real client (needs a display: xvfb-run) on a real server, both with
only this mod and faults on order (src/play), and the receiver, all on this machine. About 13 minutes; downloads and folders lie in run/.

  cd diag && ./gradlew build && xvfb-run -a -s "-screen 0 1280x720x24" python3 check_play.py [--dir ../run/play]

Between the mod and the receiver stands a proxy that can go away or cut connections in the middle. Shown: the data grows
at the receiver during the game; a receiver that is away and cut uploads lose nothing; after kill -9 of the client all of
it arrives without another start; a relaunch at once does not stop the first session's sending; a zip of version 1.0.2 is
taken; chat, addresses and the home folder's name are nowhere in what arrived; the card's numbers without nvidia-smi, with
a crash in the driver's library, and the reason where there are none; the processor's clock and load; a frame, a tick and
a server's stop that hang leave stacks that name the worker they wait for; a companion that ends in the middle of the last JFR chunk, and a server killed
together with its companion, leave nothing behind after the next start; each sound has its gain at the card; what each
part of the mod costs and how much it writes.
"""
import argparse
import csv
import glob
import os
import re
import shutil
import signal
import socket
import statistics
import subprocess
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(os.path.dirname(HERE), "tools"))
import boot_check as boot  # noqa: E402

# the last commit of the pack that had it
OLD_JAR = ("https://raw.githubusercontent.com/zentixua/open-skies-friends/064cd1ffb30961fcca6aa63304c804d348d0701b"
           "/jars/osdiag-1.0.2.jar")
KEY, PLAYER, CANARY = "check-key", "BootCheck", "canary-of-the-chat"
failures = []


def check(ok, what):
    print(("ok    " if ok else "FAILED ") + what, flush=True)
    if not ok:
        failures.append(what)


def wait(seconds, condition):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        value = condition()
        if value:
            return value
        time.sleep(1)
    return condition()


class Proxy(threading.Thread):
    """Forwards to the receiver; mode "away" takes nobody, "cut" closes each connection after some KB."""

    def __init__(self, port):
        super().__init__(daemon=True)
        self.to, self.mode, self.cuts = port, "pass", 0
        self.socket = socket.create_server(("127.0.0.1", 0))
        self.port = self.socket.getsockname()[1]
        self.start()

    def run(self):
        while True:
            a, _ = self.socket.accept()
            if self.mode == "away":
                a.close()
                continue
            b = socket.create_connection(("127.0.0.1", self.to))
            for x, y, up in ((a, b, True), (b, a, False)):
                threading.Thread(target=self.pump, args=(x, y, up), daemon=True).start()

    def pump(self, x, y, up):
        n = 0
        try:
            while data := x.recv(4096):
                n += len(data)
                if self.mode == "away" or (self.mode == "cut" and up and n > 6000):
                    self.cuts += 1
                    break
                y.sendall(data)
        except OSError:
            pass
        for s in (x, y):
            try:
                s.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass


def receiver(work):
    with open(os.path.join(work, "key"), "w") as f:
        f.write(KEY)
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    log = open(os.path.join(work, "receiver.log"), "a")
    p = subprocess.Popen([sys.executable, os.path.join(HERE, "receiver", "receiver.py"), "--bind", "127.0.0.1", "--port",
                          str(port), "--inbox", os.path.join(work, "inbox"), "--key-file", os.path.join(work, "key"),
                          "--disk-free-gib", "1"], stdout=log, stderr=log)
    return p, port


def install(folder, proxy, jar):
    for d in ("mods", "config"):
        os.makedirs(os.path.join(folder, d), exist_ok=True)
    shutil.copy(jar, os.path.join(folder, "mods"))
    shutil.copy(os.path.join(HERE, "build", "play", "faults.jar"), os.path.join(folder, "mods"))
    with open(os.path.join(folder, "config", "osdiag.properties"), "w") as f:
        f.write(f"enabled=true\nupload_url=http://127.0.0.1:{proxy.port}\nupload_key={KEY}\n")


def server(work, proxy, jar):
    _, _, neo = boot.pack_versions()
    folder = os.path.join(work, "server")
    installer = boot.download(boot.NEOFORGE.format(v=neo), os.path.join(work, "..", "boot-cache", f"neoforge-{neo}-installer.jar"))
    os.makedirs(folder)
    boot.run([boot.java(), "-jar", installer, "--install-server", folder], folder, "NeoForge installer")
    install(folder, proxy, jar)
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    with open(os.path.join(folder, "server.properties"), "w") as f:
        f.write(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nlevel-seed=open-skies\nview-distance=6\n"
                "rcon.password=canary-password\n")
    with open(os.path.join(folder, "eula.txt"), "w") as f:
        f.write("eula=true\n")
    p, log = boot.start_server(folder, neo, "2G", 300)
    return p, log, port


def client(work, proxy, jar, port, nvml=None):
    """nvml: the folder of a stand-in for NVIDIA's library. nvidia-smi is never found: the client's PATH is empty."""
    _, _, neo = boot.pack_versions()
    folder = os.path.join(work, "client")
    if not os.path.isdir(folder):
        install(folder, proxy, jar)
        with open(os.path.join(folder, "options.txt"), "w") as f:
            f.write("onboardAccessibility:false\npauseOnLostFocus:false\nskipMultiplayerWarning:true\nrenderDistance:4\n"
                    "maxFps:60\nlastServer:canary-host.example\n")
    argv = [shutil.which("portablemc"), "--main-dir", os.path.join(work, "..", "boot-cache", "minecraft"), "start", "--jvm",
            boot.java(), "--mc-dir", folder, "--username", PLAYER, "--resolution", "1280x720", "--join-server", "127.0.0.1",
            "--join-server-port", str(port), "--jvm-arg=-Xmx2G", f"neoforge::{neo}"]
    out = open(os.path.join(work, "client.log"), "a")
    # OpenAL's device without sound: the sound engine works on a machine without a sound card
    return subprocess.Popen(argv, cwd=folder, stdout=out, stderr=out, start_new_session=True,
                            env={**os.environ, "ALSOFT_DRIVERS": "null", "PATH": os.path.join(work, "no-tools"),
                                 **({"LD_LIBRARY_PATH": nvml} if nvml else {})})


def fake_nvml(work, *flags):
    folder = os.path.join(work, "nvml" + "".join(flags))
    os.makedirs(folder)
    subprocess.run(["cc", "-shared", "-fPIC", *flags, "-o", os.path.join(folder, "libnvidia-ml.so.1"),
                    os.path.join(HERE, "fake_nvml.c")], check=True)
    return folder


def text(*path):
    with open(os.path.join(*path), errors="replace") as f:
        return f.read()


def sessions(root, side):
    return sorted(p for p in glob.glob(os.path.join(root, "session-*")) if f"-{side}" in p)


def size(*path):
    p = os.path.join(*path)
    return os.path.getsize(p) if os.path.exists(p) else 0


def rows(*path):
    with open(os.path.join(*path), newline="") as f:
        return [r for r in csv.DictReader(f) if None not in r.values()]


def game_pid(session):
    with open(os.path.join(session, "info.txt")) as f:
        return int(re.search(r"^pid=(\d+)", f.read(), re.M)[1])


def companion_pid(session):
    """The process with the session's name in its command line."""
    for p in glob.glob("/proc/[0-9]*/cmdline"):
        try:
            with open(p, "rb") as f:
                if b"osdiag.Companion" in (line := f.read()) and os.path.basename(session).encode() in line:
                    return int(p.split("/")[2])
        except OSError:
            pass
    return None


def order(folder, fault, seconds):
    with open(os.path.join(folder, ".order"), "w") as f:
        f.write(str(seconds))
    os.replace(os.path.join(folder, ".order"), os.path.join(folder, "hang-" + fault))


def stacks(session, what):
    return sorted(glob.glob(os.path.join(session, "stacks", f"*{what}*.txt")))


def names_worker(files, thread):
    """In every file the thread waits in the fault, and the worker is there."""
    def stack(file, name):
        return next((s for s in text(file).split("\n\n") if s.lstrip().startswith(f'"{name}"')), "")
    return bool(files) and all("Faults.hang" in stack(f, thread) and "Faults.busy" in stack(f, "slow-worker") for f in files)


def whole_chunks(there, sizes):
    """Every chunk of sizes arrived to its last byte and the newest can be read."""
    chunks = {os.path.relpath(p, there): os.path.getsize(p) for p in glob.glob(os.path.join(there, "jfr", "*", "*.jfr"))}
    end = subprocess.run([os.path.join(os.path.dirname(boot.java()), "jfr"), "summary", os.path.join(there, max(chunks))],
                         capture_output=True, text=True, timeout=60) if chunks else None
    return chunks == sizes and end.returncode == 0 and "jdk.CPULoad" in end.stdout


def chunk_sizes(session):
    return {os.path.relpath(p, session): os.path.getsize(p) for p in glob.glob(os.path.join(session, "jfr", "*", "*.jfr"))}


def join(work, log, known):
    """Waits until the next client is in the world; returns its session's folder on the player's side."""
    def joined():
        with open(log, errors="replace") as f:
            return f.read().count("joined the game") > len(known)
    if not wait(300, joined):
        sys.exit("the client did not join: " + os.path.join(work, "client.log"))
    return next(s for s in sessions(os.path.join(work, "client", "osdiag"), "client") if s not in known)


def old_zip(work, proxy):
    """The real sender of 1.0.2 with a small recording of that version."""
    folder = os.path.join(work, "old")
    s = os.path.join(folder, "osdiag", "session-20261228-100000-client")
    os.makedirs(s)
    for name, text in (("info.txt", "start_utc_ms=0\n"), ("closed", "x"), ("player", PLAYER), ("frames.csv", "utc_ms\n1\n")):
        with open(os.path.join(s, name), "w") as f:
            f.write(text)
    jar = os.path.join(folder, "osdiag-1.0.2.jar")
    boot.download(OLD_JAR, jar)
    subprocess.run([boot.java(), "-cp", jar,
                    "ua.zentix.osdiag.Uploader", folder, f"http://127.0.0.1:{proxy.port}", KEY, str(1 << 20), "3", "0", "none"],
                   timeout=60, stdout=subprocess.DEVNULL)


def main():
    ap = argparse.ArgumentParser(description=(__doc__ or "").splitlines()[0])
    ap.add_argument("--dir", default=os.path.join(HERE, "..", "run", "play"))
    work = os.path.abspath(ap.parse_args().dir)
    if os.path.exists(work):
        sys.exit(f"{work} exists: a new directory is required")
    os.makedirs(work)
    signal.signal(signal.SIGTERM, lambda *_: sys.exit("stopped"))
    os.environ.pop("CI", None)   # the mod sends nothing from a CI run
    jar = max(glob.glob(os.path.join(HERE, "build", "libs", "osdiag-*.jar")), key=os.path.getmtime)
    rec, port = receiver(work)
    proxy = Proxy(port)
    started, playing = [rec], None
    inbox = os.path.join(work, "inbox", time.strftime("%Y-%m-%d", time.gmtime()))
    try:
        srv, log, game_port = server(work, proxy, jar)
        started.append(srv)
        playing = client(work, proxy, jar, game_port)
        first = join(work, log, [])
        there = os.path.join(inbox, os.path.basename(first))

        # 1. it grows while the game runs
        time.sleep(3)  # a teleport is seen against the place of the tick before, in the tick of joining there is none
        boot.console(srv, "gamemode creative " + PLAYER, f"op {PLAYER}", "time set 6000", f"say {CANARY}",
                     f"tp {PLAYER} 300 120 300", *(["execute at @p run summon item ~ ~-3 ~ {PickupDelay:32767,Item:{id:\"stone\",count:64}}"] * 500))
        check(wait(60, lambda: size(there, "frames.csv")), "the client's data is at the receiver during the game")
        a = size(there, "frames.csv")
        check(wait(30, lambda: size(there, "frames.csv") > a), "and it grows")
        check(wait(40, lambda: glob.glob(os.path.join(there, "shots", "*.jpg"))), "a picture arrived during the game")
        boot.console(srv, "execute at @p run playsound minecraft:entity.experience_orb.pickup master @a ~5 ~ ~")
        # a second hang while the first one lasts: both threads are seen
        server_dir, client_dir = os.path.join(work, "server"), os.path.join(work, "client")
        order(server_dir, "tick", 16)
        order(client_dir, "frame", 16)
        check(sessions(inbox, "server") and size(sessions(inbox, "server")[0], "ticks.csv"), "the server's data too")

        of_server = sessions(inbox, "server")[0]
        check(wait(60, lambda: stacks(of_server, "tick")) and names_worker(stacks(of_server, "tick"), "Server thread"),
              "a tick that hangs: its stacks arrived and name the worker")
        check(wait(60, lambda: stacks(there, "frame")) and names_worker(stacks(there, "frame"), "Render thread"),
              "a frame that hangs: the same")
        check(wait(30, lambda: "hang over: the tick stood for" in text(of_server, "session.log")), "and how long it stood")

        # only now: a stream runs dry and ends while the game hangs
        boot.console(srv, "execute at @p run playsound minecraft:music_disc.cat record @a ~5 ~ ~ 0.5")

        # 2. a receiver that is away, then connections cut in the middle
        proxy.mode = "away"
        time.sleep(35)
        a = size(there, "frames.csv")
        proxy.mode = "cut"
        time.sleep(25)
        check(proxy.cuts > 0, f"uploads were cut in the middle ({proxy.cuts})")
        proxy.mode = "pass"
        check(wait(90, lambda: size(there, "frames.csv") > a), "sending went on after both")
        time.sleep(15)

        # 3. kill -9, nothing started again
        killed = time.time() * 1000
        os.kill(game_pid(first), signal.SIGKILL)
        check(wait(120, lambda: os.path.exists(os.path.join(there, "finished"))), "all arrived after kill -9, without a new start")
        print(f"      {time.time() - killed / 1000:.0f} s after the kill")
        last = int(rows(there, "frames.csv")[-1]["utc_ms"])
        heard = [r for r in rows(there, "sounds.csv") if r["result"] == "started"]
        check(any(r["sound"] == "minecraft:entity.experience_orb.pickup" and float(r["distance"]) < 20 for r in heard),
              f"sounds with distance ({len(heard)} started)")
        orb = [float(r["gain"]) for r in heard if r["sound"] == "minecraft:entity.experience_orb.pickup" and r["gain"]]
        check(orb and 0 < orb[0] <= 1, f"with the gain at the card ({orb})")
        disc = [r["gain"] for r in rows(there, "sounds.csv") if r["sound"] == "minecraft:music_disc.cat" and r["result"] == "playing"]
        check(len(disc) > 30 and set(disc) == {"0.5"}, f"a sound that plays on has it each second ({len(disc)} rows, {set(disc)})")
        check(sum(r["gain"] != "" for r in heard) > .9 * len(heard), "nearly every sound that started has it")
        check(killed - last < 5000, f"up to {(killed - last) / 1000:.1f} s before the kill")
        for name in ("frames.csv", "session.log", "sounds.csv", "logs/latest.log"):
            with open(os.path.join(there, name), "rb") as f, open(os.path.join(first, name), "rb") as g:
                check(f.read() == g.read(), f"{name} is whole")
        times = [int(r["utc_ms"]) for r in rows(there, "frames.csv")]
        gap = max(b - a for a, b in zip(times, times[1:]))
        hitch = max(float(r["frame_ms"]) for r in rows(there, "hitches.csv"))
        check(gap < 2500 + hitch, f"no gap in the seconds (longest {gap} ms, longest frame {hitch:.0f} ms)")
        chunks = sorted(glob.glob(os.path.join(there, "jfr", "*", "*.jfr")))
        end = subprocess.run([os.path.join(os.path.dirname(boot.java()), "jfr"), "summary", chunks[-1]], capture_output=True,
                             text=True, timeout=60)
        check(end.returncode == 0 and "jdk.CPULoad" in end.stdout, f"the unfinished JFR chunk can be read ({len(chunks)} chunks)")
        with open(os.path.join(there, "end.txt")) as f:
            check("killed" in f.read(), "end.txt says killed")

        for name, folder in (("client", there), ("server", of_server)):
            machine = rows(folder, "machine.csv")[2:]
            check(len(machine) > 5 and all(r["clock_mean_mhz"] and r["load_percent"] and r["others_percent"] for r in machine),
                  f"{name}: the processor's clock and load every 10 s ({len(machine)} rows)")
            print("      " + machine[-1]["took_ms"])
        marks = text(there, "session.log")
        check("no gpu.csv: nvidia-smi: Cannot run" in marks and "; NVML: " in marks, "session.log says why there is no gpu.csv")
        check(re.search(r"intelgpu\.csv|/sys/class/drm", marks), "and what Linux offers of the card")

        # 4. killed with much unsent, relaunched at once; the card is read from the driver's library
        playing = client(work, proxy, jar, game_port, fake_nvml(work))
        second = join(work, log, [first])
        there2 = os.path.join(inbox, os.path.basename(second))
        proxy.mode = "away"
        time.sleep(40)
        os.kill(game_pid(second), signal.SIGKILL)
        playing = client(work, proxy, jar, game_port, fake_nvml(work, "-DCRASH"))
        proxy.mode = "pass"
        check(wait(150, lambda: os.path.exists(os.path.join(there2, "finished"))), "a relaunch at once did not stop the sending")
        check("gpu.csv from NVML (nvidia-smi: Cannot run" in text(there2, "session.log"), "without nvidia-smi: gpu.csv from NVML")
        check(sum(r["memory.used"] == "1234" and r["power.draw"] == "45.23" for r in rows(there2, "gpu.csv")) > 20, "a row each second")
        third = join(work, log, [first, second])
        boot.console(srv, f"kill {PLAYER}")
        time.sleep(15)
        os.kill(game_pid(third), signal.SIGTERM)
        there3 = os.path.join(inbox, os.path.basename(third))
        check(wait(120, lambda: os.path.exists(os.path.join(there3, "finished"))), "the third session arrived")

        check(re.search("gpu.csv ends: .*NVML: .*exit code", text(there3, "session.log")), "a crash in the driver's library is told")
        check("clean" in text(there3, "end.txt") and not os.path.isdir(os.path.join(there3, "crash")), "and is none of the game")

        # 5. the companion ends in the middle of the last chunk, with the launcher or the computer; the next start sends the rest
        playing = client(work, proxy, jar, game_port)
        fourth = join(work, log, [first, second, third])
        there4 = os.path.join(inbox, os.path.basename(fourth))
        companion = companion_pid(fourth)
        time.sleep(20)
        os.kill(game_pid(fourth), signal.SIGTERM)
        cut = {}
        end = time.monotonic() + 60
        while not cut and time.monotonic() < end:
            cut = {p: n for p, n in chunk_sizes(there4).items() if n < size(fourth, p)}
            time.sleep(.01)
        os.kill(companion, signal.SIGKILL)
        time.sleep(2)
        sizes = chunk_sizes(fourth)
        cut = {p: (n, sizes[p]) for p, n in chunk_sizes(there4).items() if n < sizes[p]}
        check(cut and not os.path.exists(os.path.join(there4, "finished")), f"the companion was killed in the middle of a chunk {cut}")
        playing = client(work, proxy, jar, game_port)
        fifth = join(work, log, [first, second, third, fourth])
        check(wait(150, lambda: os.path.exists(os.path.join(there4, "finished"))), "the next start sent the rest")
        check(whole_chunks(there4, sizes), "the chunk is whole and can be read")
        check("taken over by" in text(there4, "session.log") and "clean" in text(there4, "end.txt"), "and session.log tells it")
        os.kill(game_pid(fifth), signal.SIGTERM)

        # 6. the server hangs in its stop, is killed with its companion, as a container that is stopped, and starts again
        order(server_dir, "stop", 600)
        srv.stdin.write("stop\n")
        srv.stdin.flush()
        check(wait(60, lambda: stacks(of_server, "stop")), "a stop that hangs: stacks arrived while it lasts")
        check(wait(90, lambda: len(stacks(of_server, "stop")) == 2), "and again after 60 s")
        check(names_worker(stacks(of_server, "stop"), "Server thread"), "they name the worker it waits for")
        local = sessions(os.path.join(server_dir, "osdiag"), "server")[0]
        with open(os.path.join(server_dir, "logs", "latest.log"), "a") as f:
            pids = [game_pid(local), companion_pid(local)]
            f.write("[12:00:00] [Server thread/INFO]: the last line before the kill\n")
        for p in pids:
            os.kill(p, signal.SIGKILL)
        srv.wait()
        check(not os.path.exists(os.path.join(of_server, "finished")), "the server and its companion are killed at once")
        srv, log = boot.start_server(server_dir, boot.pack_versions()[2], "2G", 300)
        started.append(srv)
        check(wait(120, lambda: os.path.exists(os.path.join(of_server, "finished"))), "the server's session arrived")
        with open(os.path.join(of_server, "session.log")) as f:
            marks = f.read()
        for mark in (f"join {PLAYER}", f"teleport {PLAYER}", f"death {PLAYER}", "command Server op\n",
                     f"command Server tp {PLAYER} 300 120 300", "world stopping"):
            check(mark in marks, f"mark: {mark.strip()}")
        check("killed" in text(of_server, "end.txt") and whole_chunks(of_server, chunk_sizes(local)), "with its last JFR chunk")
        check("the last line before the kill" in text(of_server, "logs", "latest.log"), "and the log's last line")
        boot.stop_server(srv, server_dir, log, 120)
        check(wait(120, lambda: all(os.path.exists(os.path.join(s, "finished")) for s in sessions(inbox, "server"))),
              "the second server's session arrived")
        check(max(int(r["dropped_items"]) for r in rows(of_server, "ticks.csv")) >= 400, "dropped items are counted each second")

        old_zip(work, proxy)
        check(glob.glob(os.path.join(inbox, "*.zip")), "a zip of 1.0.2 is taken")
        personal(inbox)
        cost(there, of_server)
    finally:
        if playing and playing.poll() is None:
            boot.stop_group(playing)
        for p in reversed(started):
            if p.poll() is None:
                p.terminate()
    print(f"\n{len(failures)} failed" if failures else "\nall passed")
    sys.exit(bool(failures))


def personal(inbox):
    bad = [s.encode() for s in (CANARY, "canary-password", "canary-host", "127.0.0.1:", os.path.expanduser("~") + "/")]
    found = set()
    for d, _, names in os.walk(inbox):
        for n in names:
            with open(os.path.join(d, n), "rb") as f:
                data = f.read()
            found |= {f"{b.decode()} in {n}" for b in bad if b in data}
    check(not found, "no chat, address, password or home folder in what arrived" + "".join("\n      " + x for x in sorted(found)))


def cost(c, s):
    frames = [r for r in rows(c, "frames.csv") if r["in_world"] == "1"][10:]
    longest = [float(r["own_max_ms"]) for r in frames]
    share = [float(r["own_sum_ms"]) / 10 for r in frames]
    print(f"client: own time {statistics.mean(share):.2f} % of a second on average; the longest in a frame: median second "
          f"{statistics.median(longest):.2f} ms, 99 % {sorted(longest)[int(len(longest) * .99)]:.2f} ms, worst {max(longest):.2f} ms; "
          f"{statistics.median(int(r['frames']) for r in frames)} FPS")
    ticks = [float(r["own_max_ms"]) for r in rows(s, "ticks.csv")][10:]
    print(f"server: the longest own time in a tick: median second {statistics.median(ticks):.2f} ms, worst {max(ticks):.2f} ms")
    for name, table in (("client", [r for r in rows(c, "frames.csv") if r["in_world"] == "1"]), ("server", rows(s, "ticks.csv"))):
        parts = {}
        for i, r in enumerate(table):
            for part in r["own_parts_max/cpu_ms"].split():
                what, value = part.split("=")
                parts.setdefault(what, []).append((float(value.split("/")[0]), value, i))
        print(f"{name}: the longest of each part, on the clock/on the processor in ms, in {len(table)} s; after the first 10 s")
        for what, v in sorted(parts.items(), key=lambda x: -max(x[1])[0]):
            print(f"  {what:14}{max(v)[1]:>14}{max([x for x in v if x[2] >= 10], default=(0, '-'))[1]:>14}")
    for name, folder, table in (("client", c, "frames.csv"), ("server", s, "ticks.csv")):
        r = rows(folder, table)
        hours = (int(r[-1]["utc_ms"]) - int(r[0]["utc_ms"])) / 3.6e6
        kinds = {}
        for d, _, names in os.walk(folder):
            for n in names:
                k = "jfr" if n.endswith(".jfr") else "pictures" if n.endswith(".jpg") else n if "/" not in n else n
                kinds[k] = kinds.get(k, 0) + size(d, n)
        top = sorted(kinds.items(), key=lambda x: -x[1])[:7]
        print(f"{name}: {sum(kinds.values()) / hours / 1e6:.0f} MB an hour before compression: "
              + ", ".join(f"{k} {v / hours / 1e6:.1f}" for k, v in top))


if __name__ == "__main__":
    main()
