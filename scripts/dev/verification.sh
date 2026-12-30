#!/bin/sh
# Regenerates gradle/verification-metadata.xml and gradle/verification-keyring.keys (Gradle dependency verification, ADR 0022) after a
# dependency change: a version in gradle/libs.versions.toml, a dependency or plugin in a *.gradle.kts, or a Gradle upgrade. CI fails a pull
# request that changes those without this file (scripts/check/verification.sh), and Gradle fails any build that resolves an artifact the
# file does not list.
# Usage: sh scripts/dev/verification.sh [<gradle argument>...]   (added to every Gradle call; -I with the path of
# scripts/ci/maven-central-mirror.init.gradle spares Maven Central the root build's dependencies when it answers HTTP 429. The plugin
# portal still redirects to Central, so a throttled address may have to run it again)
# It starts from an empty file, so entries for versions the build no longer uses are dropped, and resolves every resolvable configuration
# of every project of the root build and of build-logic (an init script registers resolveAllDependencies in each), the build script
# classpaths and the settings plugins included, without and with the iOS targets (-Pios). A key in gradle/verification-keyring.keys is
# read from there; a new key is fetched from the key servers. An artifact whose signer's key no key server has, or that is not signed,
# gets its SHA-256 instead of the key.
# It resolves from the repositories of the settings files, as a local build does; CI's mirror of Maven Central serves the same files
# (scripts/ci/maven-central-mirror.init.gradle). Runs through tyba-gradle (one Gradle at a time on the machine, scripts/dev/setup.sh)
# when it is installed, in an empty Gradle home of its own, and needs gpg. Takes about 20 minutes, most of it downloading; commit both
# files.
set -eu
cd "$(git rev-parse --show-toplevel)"

gradle=./gradlew
command -v tyba-gradle >/dev/null && gradle=tyba-gradle
ktlint=$(sed -n 's/^ktlint = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
compose=$(sed -n 's/^compose = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
kotlin=$(sed -n 's/^kotlin = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
[ -n "$ktlint" ] && [ -n "$compose" ] && [ -n "$kotlin" ] || { echo "verification.sh: no ktlint, compose or kotlin version in gradle/libs.versions.toml" >&2; exit 1; }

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
// - Compose for Desktop on the other hosts: compose.desktop.currentOs picks the artifacts of the OS and architecture Gradle runs on, and
//   .github/workflows/desktop.yml packages on Windows, macOS and both Linux runners
// - the Kotlin/Native compiler for Apple silicon: the Kotlin plugin picks the one of the host, and .github/workflows/ios.yml builds on macOS
rootProject {
    tasks.register('resolveDetached') {
        notCompatibleWithConfigurationCache('resolves at execution')
        doLast {
            def compose = project.property('verification.compose')
            def modules = ["com.pinterest.ktlint:ktlint-cli:${project.property('verification.ktlint')}"] +
                ['linux-x64', 'linux-arm64', 'windows-x64', 'macos-arm64', 'macos-x64'].collect { "org.jetbrains.compose.desktop:desktop-jvm-$it:$compose" }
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
            project.configurations.detachedConfiguration(
                project.dependencies.create("org.jetbrains.kotlin:kotlin-native-prebuilt:${project.property('verification.kotlin')}:macos-aarch64@tar.gz")
            ).files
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

# write <gradle argument>...: a Gradle call that merges what it resolves into the files
write() {
    # why: the init script resolves configurations at execution time, which neither the configuration cache nor Isolated Projects
    # allow; --no-parallel keeps one project's resolution from creating tasks in another while that one resolves
    "$gradle" --no-daemon --no-configuration-cache -Dorg.gradle.isolated-projects=false --no-parallel -I "$tmp/resolve-all.gradle" \
        -Pverification.ktlint="$ktlint" -Pverification.compose="$compose" -Pverification.kotlin="$kotlin" \
        --write-verification-metadata pgp,sha256 --export-keys "$@"
    rm -f gradle/verification-keyring.gpg
}

# plan <gradle argument>...: the same for a dry run of the tasks, without running one; the init script reads the planned tasks' inputs, and
# in dry-run mode Gradle writes the merged result to the .dryrun files
plan() {
    write --dry-run "$@"
    mv gradle/verification-metadata.dryrun.xml gradle/verification-metadata.xml
    mv gradle/verification-keyring.dryrun.keys gradle/verification-keyring.keys
    rm -f gradle/verification-keyring.dryrun.gpg
}

# why: Gradle writes only what it resolves, and with a warm Gradle home it answers some requests from its caches without resolving them
# again (a BOM that a POM imports, for one), so those would be missing; an empty Gradle home makes it fetch everything, keys included
home=$tmp/gradle-home
mkdir -p "$home"
user_home=${GRADLE_USER_HOME:-$HOME/.gradle}
# why: a lenient or off org.gradle.dependency.verification in your gradle.properties would let the run go on past an artifact that
# fails verification; the file it writes stays strict, but the run should fail the way every other build does
[ ! -f "$user_home/gradle.properties" ] ||
    sed '/^[[:space:]]*\(systemProp[.]\)\{0,1\}org[.]gradle[.]dependency[.]verification[[:space:]]*[=:]/d' \
        "$user_home/gradle.properties" > "$home/gradle.properties"
[ ! -d "$user_home/wrapper" ] || ln -s "$user_home/wrapper" "$home/wrapper"
export GRADLE_USER_HOME="$home"
write "$@" --continue resolveAllDependencies resolveDetached :build-logic:convention:resolveAllDependencies
# what CI, the nightly and the release run
plan "$@" check coverageRatchet spotlessCheck detektChecks lint koverXmlReport :build-logic:convention:check :sharedLogic:pitest \
    :androidApp:assembleDebug :androidApp:assembleRelease :androidApp:releaseApks :desktopApp:proguardReleaseJars \
    :desktopApp:createDistributable :desktopApp:createReleaseDistributable :desktopApp:packageReleaseDistributionForCurrentOS
# why: only -Pios adds :iosApp and the iOS targets of the shared modules, with the Kotlin/Native compiler and the iOS libraries
write "$@" -Pios --continue resolveAllDependencies
plan "$@" -Pios :iosApp:spotlessCheck detektIosChecks :iosApp:compileKotlinIosArm64 :iosApp:compileKotlinIosSimulatorArm64 \
    :iosApp:linkReleaseFrameworkIosArm64 :iosApp:linkDebugFrameworkIosSimulatorArm64 \
    :extension-api:linkDebugTestIosSimulatorArm64 :sharedLogic:linkDebugTestIosSimulatorArm64

f=gradle/verification-metadata.xml
# why: a key server can miss a key in one of the two passes and serve it in the other; the key then ends up both ignored and trusted,
# the ignored entry wins, and the artifacts it signed fail. Drop such entries. An ignored key with another reason stays: "PGP
# verification failed" (compose-gradle-plugin-1.12.2.module, whose published metadata differs from what was signed) makes Gradle take
# the artifact's SHA-256 instead of the signature, which fails even though the same key is trusted for the group
awk '
    FNR == NR { if (match($0, /<trusted-key id="[0-9A-F]+"/)) trusted = trusted " " substr($0, RSTART + 17, RLENGTH - 18); next }
    /<ignored-key id="[0-9A-F]+" reason="Key couldn.t be downloaded from any key server"\/>/ {
        match($0, /id="[0-9A-F]+"/)
        if (trusted ~ (substr($0, RSTART + 4, RLENGTH - 5) "( |$)")) next
    }
    { print }
' "$f" "$f" > "$tmp/metadata.xml"
mv "$tmp/metadata.xml" "$f"

# why: a key that signed several groups is trusted for a regex of their common prefix, and for org.apache and com.google that is a
# whole namespace many independent publishers sign under (one key would then pass any org.apache.* artifact). Such a regex is replaced
# by the groups the key signed in this run: gpg reads the signer of each signature (.asc) Gradle downloaded into the empty Gradle home
# under the prefix. Since it runs on every regeneration, the narrowed groups follow the dependencies
narrow='org.apache com.google'
mkdir -p "$tmp/gnupg"
chmod 700 "$tmp/gnupg"
: > "$tmp/signed"
for p in $narrow; do
    re="^$(echo "$p" | sed 's/[.]/[.]/g')(\$|([.].*))"
    keys=$(awk -v re="$re" '
        match($0, /<trusted-key id="[0-9A-F]+"/) { k = substr($0, RSTART + 17, RLENGTH - 18) }
        index($0, "group=\"" re "\" regex=\"true\"") { print k }
    ' "$f")
    [ -n "$keys" ] || continue
    files=$home/caches/modules-2/files-2.1
    (cd "$files" && find . -mindepth 5 -type f -path "./$p*" -name '*.asc') | while read -r a; do
        g=${a#./}
        g=${g%%/*}
        case $g in "$p" | "$p".*) ;; *) continue ;; esac
        id=$(gpg --homedir "$tmp/gnupg" --list-packets "$files/$a" 2>/dev/null | sed -n 's/.*keyid \([0-9A-F]*\).*/\1/p' | head -n 1)
        for k in $keys; do
            case $k in *"$id") [ -z "$id" ] || echo "$k $re $g" >> "$tmp/signed" ;; esac
        done
    done
    for k in $keys; do
        grep -q "^$k " "$tmp/signed" || {
            echo "verification.sh: found no artifact under $p signed by $k; $f keeps its regex, narrow it by hand" >&2
            exit 1
        }
    done
done
# why: the group names come from cache directory names and go into XML unescaped; a name outside the Maven group alphabet is
# refused (checked here, in the main shell, since the loop above runs in a pipeline subshell where an exit would not stop the script)
while read -r _ _ g; do
    case $g in *[!A-Za-z0-9._-]*)
        echo "verification.sh: group name '$g' has characters outside A-Za-z0-9._-; narrowing not applied to $f" >&2
        exit 1
        ;;
    esac
done < "$tmp/signed"
sort -u "$tmp/signed" | awk '
    FNR == NR { groups[$1 SUBSEP $2] = groups[$1 SUBSEP $2] " " $3; next }
    match($0, /<trusted-key id="[0-9A-F]+"/) { k = substr($0, RSTART + 17, RLENGTH - 18) }
    match($0, /group="[^"]+" regex="true"/) && ((k SUBSEP substr($0, RSTART + 7, RLENGTH - 21)) in groups) {
        n = split(groups[k SUBSEP substr($0, RSTART + 7, RLENGTH - 21)], gs, " ")
        if ($0 ~ /<trusting /) { for (i = 1; i <= n; i++) print "            <trusting group=\"" gs[i] "\"/>"; next }
        if (n == 1) { print "         <trusted-key id=\"" k "\" group=\"" gs[1] "\"/>"; next }
        print "         <trusted-key id=\"" k "\">"
        for (i = 1; i <= n; i++) print "            <trusting group=\"" gs[i] "\"/>"
        print "         </trusted-key>"
        next
    }
    { print }
' - "$f" > "$tmp/metadata.xml"
mv "$tmp/metadata.xml" "$f"
echo "verification.sh: $(grep -c '<trusted-key ' "$f") trusted keys, $(grep -c '<component ' "$f") components listed by SHA-256" \
    "($(grep -c 'reason="Artifact is not signed"' "$f") artifacts unsigned, $(grep -c "reason=\"A key couldn't be downloaded\"" "$f") signed by a key no key server has)"
