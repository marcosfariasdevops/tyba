# 0022: Gradle verifies every dependency against checksums in the tree

Status: accepted

## Context
Gradle downloaded dependencies from Maven Central, Google's Maven, JitPack and the plugin portal and used whatever came back. A tampered artifact, a compromised mirror or a hijacked JitPack build would reach the build, the tests and the release packages unnoticed. The JDK and the Gradle distribution were already pinned by checksum (`scripts/ci/jdk.sh`, `gradle-wrapper.properties`); the dependencies were not.

## Decision
- Gradle's dependency verification is on in strict mode for every build, local and CI: `gradle/verification-metadata.xml` lists the trusted PGP keys and, for each artifact that has no usable signature, its SHA-256. The public keys are in `gradle/verification-keyring.keys`, so builds read them from the tree.
- PGP where the publisher signs and a key server has the key; SHA-256 otherwise (unsigned artifacts, keys no key server serves, a signature that does not verify). Most trusted keys cover a whole group, so the next release of the same publisher verifies against the same key.
- `sh scripts/dev/verification.sh` regenerates both files from scratch: it resolves every configuration of every project and of `build-logic`, and plans the CI, nightly and release task graphs. How it works is in [docs/build-performance.md](../build-performance.md#dependency-verification).
- `scripts/check/verification.sh` (the `checks` job and `scripts/check/fast.sh`) fails a pull request that changes a dependency without changing the file.
- Sources and Javadoc jars, which only the IDE fetches, are trusted without an entry. The `dependency-submission` job runs lenient, since the action brings its own plugin. CI's mirror of Maven Central stays out of the repositories that hold the plugin portal, whose copy of a plugin can differ from Central's.

## Alternatives
- SHA-256 only: simpler, but a checksum taken from a tampered artifact trusts it forever; a key carries over to the next release of the same publisher.
- Lenient mode: reports a mismatch and builds anyway, so nothing stops a tampered artifact.
- Rely on HTTPS and the repositories: protects the transfer, not the content the repository holds.

## Consequences
- Every dependency bump, Dependabot's included, needs the script run and both files committed; CI names the script when it is missing.
- A build that resolves something the file does not list fails, also locally; regenerate rather than turning verification off.
- The file holds about 1,000 lines of generated XML; review its diff for new keys and for SHA-256 entries that replace a key.
