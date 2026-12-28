#!/bin/sh
# The verdict of ci.yml's check job, the one branch protection requires (ADR 0016): every job that has work must have succeeded.
# why: "skipped" is right only for a job with nothing to do. A job that was skipped, cancelled or never reported although
# affected.sh gave it tasks would leave tests unrun behind a green check (#1505)
# Usage: NEEDS='<toJSON(needs)>' BASE_REF=<base branch, empty on a push> sh scripts/ci/gate.sh
set -eu
: "${NEEDS:?}"
bad=0
result() { printf '%s' "$NEEDS" | jq -r --arg j "$1" '.[$j].result // "missing"'; }
tasks() { printf '%s' "$NEEDS" | jq -r --arg o "$1" '.checks.outputs[$o] // ""'; }

# job <name> <the affected.sh outputs that give it work>
job() {
    name=$1
    shift
    work=
    for o in "$@"; do work="$work$(tasks "$o")"; done
    r=$(result "$name")
    case $r in
        success) echo "$name: success" ;;
        skipped) if [ -z "$work" ]; then echo "$name: skipped, nothing to do"; else echo "$name: skipped although it has tasks"; bad=1; fi ;;
        *) echo "$name: $r"; bad=1 ;;
    esac
}

# idle <name>: a job the other gate replaces, which must not have failed
idle() {
    r=$(result "$1")
    case $r in success | skipped) echo "$1: $r, not part of this gate" ;; *) echo "$1: $r"; bad=1 ;; esac
}

r=$(result checks)
echo "checks: $r"
[ "$r" = success ] || bad=1
job configure spotless static check lint compile
job ios ios
case ${BASE_REF:-} in
    milestone/*)
        job compile compile
        # why: compile-ui has work only when the compile tasks test sharedUI (#2249)
        case $(tasks compile) in
            *:sharedUI:compileTestKotlinJvm*) job compile-ui compile ;;
            *) idle compile-ui ;;
        esac
        job static static spotless
        job lint lint
        for j in tests android-tests goldens; do idle "$j"; done
        ;;
    *)
        job static static spotless
        job tests check
        job android-tests android
        job goldens goldens
        job lint lint
        idle compile
        idle compile-ui
        ;;
esac
# why: a job added to the check job's needs and not to the lists above would otherwise fail behind a green check
for j in $(printf '%s' "$NEEDS" | jq -r 'keys_unsorted[]'); do
    case $j in
        checks | configure | static | tests | android-tests | goldens | lint | compile | compile-ui | ios) ;;
        *) echo "$j: gate.sh does not know this job"; bad=1 ;;
    esac
done
exit $bad
