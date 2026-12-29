# Receiver of Open Skies Diagnostics

`receiver.py`: one file, Python 3.10 or newer, standard library only. What it takes, its limits and its protocol are in its
header. Tests: `python3 test_receiver.py`.

## Deploying on netcup (user ubuntu, no sudo)

The port (25580), the key file and the inbox stay as they are; players on 1.0.2 go on sending zips.

```sh
systemctl --user cat diag-receiver.service > ~/diag-receiver/old.service    # the way back
cp -n ~/diag-receiver/receiver.py ~/diag-receiver/receiver-old.py 2>/dev/null || true
B=https://raw.githubusercontent.com/zentixua/open-skies-friends/main/diag/receiver
curl -fsSo ~/diag-receiver/receiver.py $B/receiver.py
curl -fsSo ~/.config/systemd/user/diag-receiver.service $B/diag-receiver.service
systemctl --user daemon-reload && systemctl --user restart diag-receiver && systemctl --user enable diag-receiver
```

Check: `journalctl --user -u diag-receiver -n 5` says `listening on 25580`, and

```sh
curl -si -H "X-Diag-Key: $(cat ~/diag-receiver/key)" http://127.0.0.1:25580/time    # 204 with X-Time-Ms
```

`loginctl show-user ubuntu -p Linger` must say `yes`, or the service ends with the last login (it is so for today's one).
At least 100 GB of the disk stay free: with less than that the receiver answers 507 and the players' computers keep the data
and try again; `--disk-free-gib` in the unit changes it. Deploy the receiver **before** the pack gets the new jar: the old
receiver does not know folders that grow.
