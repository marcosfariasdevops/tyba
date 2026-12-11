# 0018: Transitive dependencies with advisories get a version floor

Status: accepted

## Context
GitHub's dependency graph raises Dependabot alerts on transitive versions that build plugins bring. None ships in a package and the build reads only our own inputs, but the tree holds zero findings ([zero findings](0015-zero-findings-gate.md)), and waiting for each plugin to move leaves alerts open for months. Dependabot opens no fix for a transitive Gradle version.

## Decision
- A file lists the lowest version Gradle may resolve for each flagged module, with a comment naming who brings it and the advisory.
- A resolution rule in every configuration of every project, the build script classpath included, raises a request below the floor to the floor. A request for more is left alone.
- A line goes once nothing asks for less than it. A new alert on a transitive version gets a line, not a dismissal.
- The file, the rule and the version comparison are in [docs/build-performance.md](../build-performance.md).

## Alternatives
- Dismiss the alerts as build-only: a dismissal hides the next alert on the same package, and APK signing does run the old library.
- Dependency constraints in each module: they miss the build script classpath and configurations that plugins create.
- Wait for the plugins to update: no date, and the alerts stay open.

## Consequences
- The flagged versions leave the build classpath, the tests and the graph GitHub reads.
- A plugin runs on a newer patch or minor of a library than it was tested with; CI's full build tells us if it still works.
