# Grill: review fixes, wave 1

The items are issues #356, #362, #366, #370, #371, #372, #375, #376, #379 and #380 from the 2026-11-28 review. Each issue body names the locations, the fix and the acceptance test. The user already settled the open product questions:

- #377 and #369 hold ADR decisions; neither is in this wave.

Assumptions for the planner:
- Each fix comes with a unit test in the module's existing test source set (commonTest or jvmTest); acceptance commands run only those tests (`./gradlew :<module>:jvmTest --tests '*FooTest'`), never a whole module suite or `check`.
- Gradle runs under `flock /tmp/tyba-gradle.lock` because the machine has about 12 GB.
- Android-only code (#376, the Media3 half of #362) has no JVM test host; acceptance there is `./gradlew :androidApp:compileDebugKotlin` plus tests of the shared logic.
- #380 (CI) changes only workflows and scripts; acceptance is `sh -n` on changed scripts and `actionlint`-free YAML checks that exist locally (`python3 -c 'import yaml'` parse).
- Docs describe the present; no plan or write-up goes into docs/ outside this batch dir, which is removed before the merge request.
