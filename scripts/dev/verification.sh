#!/bin/sh
# Regenerates gradle/verification-metadata.xml and gradle/verification-keyring.keys (Gradle dependency verification, ADR 0022) after a
# dependency change: a version in gradle/libs.versions.toml, a dependency or plugin in a *.gradle.kts, or a Gradle upgrade. CI fails a pull
# request that changes those without this file (scripts/check/verification.sh), and Gradle fails any build that resolves an artifact the
# file does not list.
# Usage: sh scripts/dev/verification.sh
# It starts from an empty file, so entries for versions the build no longer uses are dropped, and resolves every resolvable configuration
# of every project of the root build and of build-logic (an init script registers resolveAllDependencies in each), the build script
# classpaths and the settings plugins included. A key in gradle/verification-keyring.keys is read from there; a new key is fetched from
# the key servers. An artifact whose signer's key no key server has, or that is not signed, gets its SHA-256 instead of the key.
# It resolves from the repositories of the settings files, as a local build does; CI's mirror of Maven Central serves the same files
# (scripts/ci/maven-central-mirror.init.gradle). Runs through tyba-gradle (one Gradle at a time on the machine, scripts/dev/setup.sh)
# when it is installed, in an empty Gradle home of its own. Takes about 20 minutes, most of it downloading; commit both files.
set -eu
cd "$(git rev-parse --show-toplevel)"

gradle=./gradlew
command -v tyba-gradle >/dev/null && gradle=tyba-gradle
ktlint=$(sed -n 's/^ktlint = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
compose=$(sed -n 's/^compose = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
[ -n "$ktlint" ] && [ -n "$compose" ] || { echo "verification.sh: no ktlint or compose version in gradle/libs.versions.toml" >&2; exit 1; }

# why: the empty Gradle home below fills with every dependency of the build (several GB), more than a tmpfs /tmp may hold; build/ is
# on the checkout's disk and ignored by git
mkdir -p build
tmp=$(mktemp -d "$PWD/build/verification.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
# why: Gradle writes metadata only for what the build resolves; a task that resolves every configuration covers what no single task
# graph does (the release, nightly and packaging tasks' configurations, every Android variant)
cat > "$tmp/resolve-all.gradle" <<'EOF'
// why: some plugins resolve detached configurations for a task's inputs (KSP its analysis API, AboutLibraries the POM files), which
// no configuration of the project holds; reading every input of the planned tasks resolves those too, also in a dry run
gradle.taskGraph.whenReady { graph ->
    graph.allTasks.each { t ->
        try { t.inputs.files.files } catch (Exception e) { println "verification.sh: could not read the inputs of ${t.path}: ${e.message}" }
    }
}
// resolveDetached: what plugins and other runners resolve in configurations no project holds, at the coordinates they use
// - ktlint: Spotless resolves it in a detached configuration of its own only when its task runs or the configuration cache stores it,
//   neither of which happens here
// - Compose for Desktop on Windows and macOS: compose.desktop.currentOs picks the artifacts of the OS Gradle runs on, and
//   .github/workflows/desktop.yml packages on Windows and macOS runners
rootProject {
    tasks.register('resolveDetached') {
        notCompatibleWithConfigurationCache('resolves at execution')
        doLast {
            def compose = project.property('verification.compose')
            def modules = ["com.pinterest.ktlint:ktlint-cli:${project.property('verification.ktlint')}"] +
                ['windows-x64', 'macos-arm64', 'macos-x64'].collect { "org.jetbrains.compose.desktop:desktop-jvm-$it:$compose" }
            modules.each { m ->
                def c = project.configurations.detachedConfiguration(project.dependencies.create(m))
                // why: the attributes a JVM runtime classpath asks with; without them Gradle cannot pick the JVM variant of a multiplatform
                // dependency
                c.attributes {
                    attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage, Usage.JAVA_RUNTIME))
                    attribute(Category.CATEGORY_ATTRIBUTE, project.objects.named(Category, Category.LIBRARY))
                    attribute(Bundling.BUNDLING_ATTRIBUTE, project.objects.named(Bundling, Bundling.EXTERNAL))
                    attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, project.objects.named(LibraryElements, LibraryElements.JAR))
                    attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, project.objects.named(TargetJvmEnvironment, TargetJvmEnvironment.STANDARD_JVM))
                }
                c.files
            }
        }
    }
}
allprojects {
    tasks.register('resolveAllDependencies') {
        notCompatibleWithConfigurationCache('resolves every configuration at execution')
        doLast {
            // why: AGP's *ForLint copies hold the same artifacts as the classpaths they copy, and resolving one before AGP creates its lint
            // model task (which another project's resolution can trigger) fails the build with "Cannot mutate the hierarchy"
            def cs = (project.buildscript.configurations + project.configurations).findAll { it.canBeResolved && !it.name.endsWith('ForLint') }
            // why: only external artifacts are verified; a project dependency of an Android configuration needs an artifact type to pick a
            // variant, which a plain view does not give
            cs.each { c ->
                c.incoming.artifactView {
                    lenient = true
                    componentFilter { it instanceof org.gradle.api.artifacts.component.ModuleComponentIdentifier }
                }.files.files
            }
        }
    }
}
EOF

# why: only the configuration is kept, so a removed or bumped dependency leaves no stale entry behind. Sources and Javadoc jars are only
# read by the IDE, which fetches them for whatever it opens, so they are trusted rather than listed
cat > gradle/verification-metadata.xml <<'EOF'
<?xml version="1.0" encoding="UTF-8"?>
<verification-metadata xmlns="https://schema.gradle.org/dependency-verification" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="https://schema.gradle.org/dependency-verification https://schema.gradle.org/dependency-verification/dependency-verification-1.4.xsd">
   <configuration>
      <verify-metadata>true</verify-metadata>
      <verify-signatures>true</verify-signatures>
      <keyring-format>armored</keyring-format>
      <trusted-artifacts>
         <trust file=".*-javadoc[.]jar" regex="true"/>
         <trust file=".*-sources[.]jar" regex="true"/>
      </trusted-artifacts>
   </configuration>
   <components/>
</verification-metadata>
EOF

# resolve [<gradle argument>...]: both passes below, with the arguments added; each merges into what the file already holds
resolve() {
    # why: the init script resolves configurations at execution time, which neither the configuration cache nor Isolated Projects
    # allow; --no-parallel keeps one project's resolution from creating tasks in another while that one resolves
    "$gradle" --no-configuration-cache -Dorg.gradle.isolated-projects=false --no-parallel -I "$tmp/resolve-all.gradle" "$@" \
        -Pverification.ktlint="$ktlint" -Pverification.compose="$compose" --write-verification-metadata pgp,sha256 --export-keys --continue \
        resolveAllDependencies resolveDetached :build-logic:convention:resolveAllDependencies
    rm -f gradle/verification-keyring.gpg
    # why: a dry run of what CI, the nightly and the release run plans those graphs without running a task, and the init script reads
    # the planned tasks' inputs; in dry-run mode Gradle writes the merged result to the .dryrun files
    "$gradle" --no-configuration-cache -Dorg.gradle.isolated-projects=false --no-parallel -I "$tmp/resolve-all.gradle" "$@" \
        --write-verification-metadata pgp,sha256 --export-keys --dry-run \
        check coverageRatchet spotlessCheck detektChecks lint koverXmlReport :build-logic:convention:check :sharedLogic:pitest \
        :androidApp:assembleDebug :androidApp:assembleRelease :androidApp:releaseApks :desktopApp:proguardReleaseJars \
        :desktopApp:createDistributable :desktopApp:createReleaseDistributable :desktopApp:packageReleaseDistributionForCurrentOS
    mv gradle/verification-metadata.dryrun.xml gradle/verification-metadata.xml
    mv gradle/verification-keyring.dryrun.keys gradle/verification-keyring.keys
    rm -f gradle/verification-keyring.dryrun.gpg
}

# why: Gradle writes only what it resolves, and with a warm Gradle home it answers some requests from its caches without resolving them
# again (a BOM that a POM imports, for one), so those would be missing; an empty Gradle home makes it fetch everything, keys included
home=$tmp/gradle-home
mkdir -p "$home"
user_home=${GRADLE_USER_HOME:-$HOME/.gradle}
[ ! -f "$user_home/gradle.properties" ] || cp "$user_home/gradle.properties" "$home/"
[ ! -d "$user_home/wrapper" ] || ln -s "$user_home/wrapper" "$home/wrapper"
GRADLE_USER_HOME=$home resolve --no-daemon

f=gradle/verification-metadata.xml
# why: a key server can miss a key in one of the two passes and serve it in the other; the key then ends up both ignored and trusted,
# the ignored entry wins, and the artifacts it signed fail. Drop such entries
awk '
    FNR == NR { if (match($0, /<trusted-key id="[0-9A-F]+"/)) trusted = trusted " " substr($0, RSTART + 17, RLENGTH - 18); next }
    /<ignored-key id="[0-9A-F]+" reason="Key couldn.t be downloaded from any key server"\/>/ {
        match($0, /id="[0-9A-F]+"/)
        if (trusted ~ (substr($0, RSTART + 4, RLENGTH - 5) "( |$)")) next
    }
    { print }
' "$f" "$f" > "$tmp/metadata.xml"
mv "$tmp/metadata.xml" "$f"
echo "verification.sh: $(grep -c '<trusted-key ' "$f") trusted keys, $(grep -c '<component ' "$f") components listed by SHA-256" \
    "($(grep -c 'reason="Artifact is not signed"' "$f") artifacts unsigned, $(grep -c "reason=\"A key couldn't be downloaded\"" "$f") signed by a key no key server has)"
