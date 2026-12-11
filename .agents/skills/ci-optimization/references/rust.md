# Rust

Prefix `RUST-`. Cargo settings that change CI time.

### RUST-01: Turn incremental compilation off in CI.

- Applies: rust
- Level: should
- Source: https://doc.rust-lang.org/cargo/reference/profiles.html#incremental

`CARGO_INCREMENTAL=0`. A fresh checkout gets new mtimes, so the incremental state is rebuilt anyway, and it makes the cached `target` larger.

### RUST-02: Let clippy, the tests and the docs share one profile, so build scripts are built once.

- Applies: rust
- Level: should
- Source: https://doc.rust-lang.org/cargo/reference/profiles.html

`cargo test --profile dev` reuses the artefacts `cargo clippy` built when the settings match; a separate `[profile.test]` name changes the metadata hash and rebuilds every build script (cxx-qt's C++ among them).

### RUST-03: Lower debug info where nothing reads it.

- Applies: rust
- Level: should
- Source: https://doc.rust-lang.org/cargo/guide/build-performance.html

`[profile.dev] debug = "line-tables-only"` (or `0` for dependencies via `[profile.dev.package."*"]`) cuts compile and link time and the size of the cached `target`; backtraces keep their line numbers.

### RUST-04: Link with a faster linker where the build links.

- Applies: rust
- Level: should
- Source: https://doc.rust-lang.org/cargo/guide/build-performance.html

`mold` or `lld` (`-C link-arg=-fuse-ld=mold`, or `[target.<triple>] linker`/`rustflags` in `.cargo/config.toml`). Test binaries are many links; the gain grows with their number.

### RUST-05: Run the tests once, under coverage when coverage is the gate.

- Applies: rust
- Level: should
- Source: https://doc.rust-lang.org/cargo/guide/continuous-integration.html

`cargo llvm-cov` runs the tests; a separate `cargo test` before it builds and runs everything a second time. Doctests are the exception when the coverage tool does not run them.

### RUST-06: Measure before reaching for a compile cache or a test runner.

- Applies: rust
- Level: should
- Source: https://nnethercote.github.io/perf-book/compile-times.html

`cargo build --timings` shows which crates are on the critical path. sccache pays off with a shared, persistent store (a self-hosted runner's volume); on hosted runners a cached `target` usually does the same for less. cargo-nextest (https://nexte.st/) pays off when tests take minutes, not seconds.
