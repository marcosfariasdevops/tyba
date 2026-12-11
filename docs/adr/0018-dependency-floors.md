# 0018: Transitive dependencies with advisories get a version floor

Status: accepted

## Context
GitHub's dependency graph raises Dependabot alerts on transitive versions that plugins bring: the Android Gradle Plugin brings old Bouncy Castle (it signs the APK with it), Guava, Wire, jose4j and JDOM; Android lint brings old commons-lang3 and HttpClient; Kover's reporter brings an old FreeMarker; Roborazzi's Truth brings an old Guava to the screen tests. None ships in a package and the build reads only our own inputs, but the tree holds zero findings ([ADR 0015](0015-zero-findings-gate.md)), and waiting for each plugin to move leaves alerts open for months. Dependabot opens no fix for a transitive Gradle version.

## Decision
- `gradle/dependency-floors.txt` lists, one `group:name:version` per line with a comment naming who brings it and the advisory, the lowest version Gradle may resolve for that module.
- `settings.gradle.kts` adds a resolution rule to every configuration of every project, the build script classpath included: a request for less than the floor resolves to the floor (`because` names this decision in `dependencyInsight`). A request for more, or a dynamic version, is left alone.
- A line goes once nothing asks for less than it. A new alert on a transitive version gets a line, not a dismissal.
- The comparison reads only the numbers: a request for Guava below 33.7.2 resolves to `33.7.2-jre`, one at or above keeps its own flavour, and Guava's Gradle metadata gives Android builds the Android variant either way.

## Alternatives
- Dismiss the alerts as build-only: a dismissed alert hides the next one on the same package, and APK signing does run the old Bouncy Castle.
- Dependency constraints in each module: they miss the build script classpath and configurations plugins create themselves (lint, Kover's reporter).
- Wait for AGP, lint and Kover to update: no date, and the alerts stay open.

## Consequences
- The flagged versions leave the build classpath, the tests and the graph GitHub reads, and the alerts close once the change reaches `master`.
- A plugin runs on a newer patch or minor of a library than it was tested with; CI's full build tells us if it still works.
