# 0018: Transitive dependencies with advisories get a version floor

Status: accepted

## Context
GitHub's dependency graph raises Dependabot alerts on transitive versions that build plugins bring. None ships in a package and the build reads only our own inputs, but the tree holds zero findings ([zero findings](0015-zero-findings-gate.md)), and waiting for each plugin to move leaves alerts open for months. Dependabot opens no fix for a transitive Gradle version.

## Decision
- A file lists the lowest version Gradle may resolve for each flagged module, with a comment naming who brings it and the advisory.
- Each floor is a Gradle dependency constraint whose `because` names who brings the module and the advisory: the convention plugins put them in a bucket that every resolvable configuration of every module extends, plugin-created ones included, and the root build script adds them to the build script classpath. A constraint only raises a module the graph already holds; a request for more wins.
- A line goes once nothing asks for less than it. A new alert on a transitive version gets a line, not a dismissal.
- The file and how the constraints reach each classpath are in [docs/build-performance.md](../build-performance.md).

## Alternatives
- Dismiss the alerts as build-only: a dismissal hides the next alert on the same package, and APK signing does run the old library.
- A resolution rule (`eachDependency`) applied from `settings.gradle.kts` to every configuration of every project: it worked, but Gradle documents dependency constraints as the way to raise a transitive version, and a settings-wide hook reaches into every project.
- Constraints on `implementation` only, or a `java-platform` module: configurations that plugins create (lint, Kover, detekt) and the build script classpath extend neither.
- Wait for the plugins to update: no date, and the alerts stay open.

## Consequences
- The flagged versions leave the build classpath, the tests and the graph GitHub reads.
- A plugin runs on a newer patch or minor of a library than it was tested with; CI's full build tells us if it still works.
