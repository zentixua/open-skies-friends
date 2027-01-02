# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.3.jar`: Open Skies Diagnostics 1.1.3, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `ee7ff96b05553c6a27cd0c80f9724aad13ada088f6a55d9d0253be94571728c0`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+2718cf2d45.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 2718cf2d. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin, and the other two are rebuilt from the release's commit in the same PR.
  sha256 `3d5098facb4551ff87cce2bdcdf7841e3ba930393d4bbc3e21dd95d10aeb185b` incoming-4.0.0-dev+2718cf2d45.jar
  sha256 `f4cd0930ac2bdb05fc791b3c53744bc4f530fcc2f1040d81316d2abd2398f722` zentix_explosions-4.0.0-dev+2718cf2d45.jar
  sha256 `73a4fcc9d0a714619d8e0504507b0357724dcf5aedfcc858d8d02c8d95f3f1ed` zentix_fires-4.0.0-dev+2718cf2d45.jar
