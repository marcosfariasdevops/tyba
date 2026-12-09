# 0147: Dependency floors for flagged transitive versions

Status: accepted, 2026-12-09. Issue #530.

## Context
GitHub's dependency graph of `master` raised 12 Dependabot alerts, every one on a transitive version: the Android Gradle Plugin brings old Bouncy Castle (it signs the APK with it), Guava, Wire, jose4j and JDOM; Android lint brings old commons-lang3 and HttpClient; Kover's reporter brings an old FreeMarker; and Roborazzi's Truth brings Guava 28.1 to the screen tests. None ships in a package, and the build only reads our own inputs, but the tree holds zero findings ([ADR 0099](0099-zero-findings-every-standard-rule.md)), and waiting for each plugin to move leaves them open for months. Dependabot opens no fix for a transitive Gradle version.

## Decision
- `gradle/dependency-floors.txt` lists, one `group:name:version` a line with a comment saying who brings it and which advisory, the lowest version Gradle may resolve for that module.
- `settings.gradle.kts` adds a resolution rule to every configuration of every project, the build script classpath included: a request for less than the floor resolves to the floor (`because` names this ADR in `dependencyInsight`). A request for more, or a dynamic version, is left alone.
- A line goes once nothing asks for less than it; a new alert on a transitive version gets a line, not a suppression.

## Consequences
- The flagged versions leave the build classpath, the tests and the dependency graph GitHub reads, and the alerts close once the change reaches `master`.
- A plugin runs on a newer patch or minor of a library than it was tested with; CI's full build is what tells us it still works.
- The floor compares only the numbers, so a request for Guava below 33.7.2 resolves to `33.7.2-jre`, and one for 33.7.2 or later keeps its own flavour; Guava's Gradle metadata gives Android builds the Android variant either way.

## Alternatives
- Dismiss the alerts as build-only: true today, but a dismissed alert hides the next one on the same package, and the APK signing path does run the old Bouncy Castle.
- Dependency constraints in each module: they miss the build script classpath and the configurations plugins create themselves (lint, Kover's reporter).
- Wait for AGP, lint and Kover to update: no date, and the alerts stay open meanwhile.
