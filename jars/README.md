# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.3.jar`: Open Skies Diagnostics 1.1.3, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `ee7ff96b05553c6a27cd0c80f9724aad13ada088f6a55d9d0253be94571728c0`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+d990a04988.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` d990a049. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `ee5e34e258599234ec2868ae515bb5ee81afcf776d9be406a3cfa31cacd0e34c` incoming-4.0.0-dev+d990a04988.jar
  sha256 `76fdb01f0e87cb7cd8006e35576513ff59798d480af7689996c1fc7e13be0233` zentix_explosions-4.0.0-dev+d990a04988.jar
  sha256 `b33c48efc6026626a4a0c4970716553cbac0556f6d74a95c338ae5ccb3e78572` zentix_fires-4.0.0-dev+d990a04988.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `4cb3915bb4848973be671cfe6d7a7806884c00f21b07aa49813a576577e3b850` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
