#!/bin/sh
# Decides which model review a pull request gets, from what its diff changes (#998, #1088), so every tool and finish.sh read the same
# answer: skip (docs other than ADRs, READMEs, string resources whose placeholders stay the same), light (agent rules, skills, dev
# machine scripts, tests only), standard (code, and any path it does not know) or deep (decisions, formats, build, gate and release
# setup, security). The highest tier of any path wins. A string resource whose placeholders change counts as code, since a wrong
# placeholder crashes the app at run time. A packaging file whose changed lines are only release notes or translated text (the
# metainfo's <release> entries, description text and xml:lang lines, the desktop file's Name[ll]= lines) is skip, so a translation
# or hand-written release notes are not deep (#1082); any other line of those files, or a tag left open, keeps them deep. Below
# deep, by what changed (#1088): a migration test is a test; a file moved with no change is light unless one of its paths is deep;
# a module build file whose changed lines are only dependency declarations is code; an edit to an existing ADR outside its decision
# section and status line is code (git's markdown diff driver names the heading each hunk sits under; without one it stays deep).
# Prints tier=<tier>, agent=<the reviewer agent to run now, empty for skip>, reason=<the deciding path>: <why> and review=<the tier
# this round needs>. With --pr, once a verdict by the pull request's author at its tier or above names commit <c> on the branch
# ("..., tier <t>, commit <c>"), the round reviews only what changed since in the files the pull request changes: review= is that
# tier, at least light and at most the pull request's tier, and since=<c> follows. A diff it cannot read (colour, a quoted path or
# one with a space, no diff header, an empty pull request diff) counts as code, and gets no lighter round.
# Usage: sh scripts/dev/review-tier.sh [--label <n>] <git range> | -   (-: a unified diff on stdin)
#        sh scripts/dev/review-tier.sh --pr <n> [--head <commit>] [--no-label]
#   (from git when origin has the pull request's head, else gh pr diff)
#   (--head: that commit instead of GitHub's head, for pr.sh; --no-label: skip editing PR labels)
# --pr and --label label pull request <n> review:<tier>, which only warns when it fails
set -euf

usage() {
    echo "usage: $0 [--label <n>] <git range> | - | --pr <n> [--head <commit>] [--no-label]" >&2
    exit 2
}
pr=''
label=''
no_label=''
source=''
head=''
while [ $# -gt 0 ]; do
    case $1 in
        --pr) pr=$2 label=$2; shift 2 ;;
        --label) label=$2; shift 2 ;;
        --no-label) no_label=1; shift ;;
        --head) head=$2; shift 2 ;;
        *) [ -z "$source" ] || usage; source=$1; shift ;;
    esac
done

attrs=$(mktemp)
trap 'rm -f "$attrs"' EXIT
# why: git's markdown driver puts the heading a hunk sits under in its header, which the ADR rule reads
echo 'docs/adr/*.md diff=markdown' > "$attrs"
git_diff() {
    git -c core.attributesFile="$attrs" diff --no-color --no-ext-diff --find-renames --src-prefix=a/ --dst-prefix=b/ "$@"
}

info=''
if [ -n "$pr" ]; then
    info=$(gh pr view "$pr" --json baseRefName,headRefOid,author,reviews 2> /dev/null) || info=''
    base=$(printf '%s' "$info" | jq -r '.baseRefName // empty' 2> /dev/null) || base=''
    [ -n "$head" ] || head=$(printf '%s' "$info" | jq -r '.headRefOid // empty' 2> /dev/null) || head=''
    if [ -n "$base" ] && [ -n "$head" ]; then
        # why: git reads a pull request of any size, where gh pr diff refuses one over 300 files (#1059)
        git fetch -q origin "$base" "refs/pull/$pr/head" 2> /dev/null || git fetch -q origin "$base" 2> /dev/null || true
        head=$(git rev-parse -q --verify "$head^{commit}" 2> /dev/null) || head=''
    fi
    if [ -n "$head" ] && git rev-parse -q --verify "origin/$base^{commit}" > /dev/null 2>&1; then
        diff=$(git_diff "origin/$base...$head")
    else
        head=''
        # why: gh colours its output when the environment forces a terminal, and a coloured header would read as no path at all
        diff=$(gh pr diff "$pr" --color=never) || { echo "review-tier.sh: cannot read the diff of #$pr" >&2; exit 1; }
    fi
    # why: a pull request always changes something, so an empty diff means it was not read
    [ -n "$diff" ] || diff="unreadable: empty"
elif [ "$source" = - ]; then
    diff=$(cat)
elif [ -n "$source" ]; then
    diff=$(git_diff "$source")
else
    usage
fi

# tier_of <path>: "<rank> <tier> <why>", rank 0 to 3
tier_of() {
    case " $(printf '%s' "$placeholders" | tr '\n' ' ') " in *" $1 "*) echo "2 standard a string's placeholders changed"; return ;; esac
    case " $(printf '%s' "$harmless" | tr '\n' ' ') " in
        *" $1 "*)
            case $1 in
                *build.gradle.kts) echo "2 standard dependency declarations of a module" ;;
                docs/adr/*) echo "2 standard an ADR edit outside its decision and status" ;;
                *) echo "0 skip release notes or translations" ;;
            esac
            return ;;
    esac
    case $1 in
        docs/adr/*) echo "3 deep a decision (ADR)" ;;
        extension-api/*) echo "3 deep the versioned extension API (ADR 0004)" ;;
        build-logic/* | *build.gradle.kts | settings.gradle.kts | gradle/* | gradle.properties | .editorconfig) echo "3 deep the build setup" ;;
        # why: after the deep directories, so a migration test in build-logic or the extension API stays deep
        */src/*Test/*Migration*.kt | */src/test/*Migration*.kt | *Migration*Test.kt | */src/*Test/*/schemas/* | */src/test/*/schemas/*)
            echo "1 light tests" ;;
        */schemas/*.json | *Migration*.kt) echo "3 deep a Room schema or migration" ;;
        .github/workflows/* | .github/actions/* | scripts/ci/* | scripts/check/* | scripts/hooks/* | config/* | .gitleaks.toml) echo "3 deep the gate" ;;
        # why: the release workflow runs these with the signing secrets and a token that writes the release
        scripts/release/* | scripts/package/* | scripts/ios/libmpv.sh) echo "3 deep the release and packaging scripts" ;;
        scripts/dev/finish.sh | scripts/dev/pr.sh | scripts/dev/review-tier.sh) echo "3 deep the review and merge scripts" ;;
        .claude/hooks/* | .claude/settings.json | .codex/hooks.json | .agents/roles/*) echo "3 deep the agent guards and roles" ;;
        packaging/* | */AndroidManifest.xml | app/iosApp/*.plist | app/iosApp/*.entitlements) echo "3 deep the sandbox and permissions" ;;
        */values*/strings*.xml)
            # why: the same match as the awk above, so only a file whose placeholders it checked can skip
            if printf '%s' "$1" | grep -Eq '/values[^/]*/strings[^/]*\.xml$'; then echo "0 skip a string resource"; else echo "2 standard code"; fi ;;
        AGENTS.md | */AGENTS.md | CLAUDE.md) echo "1 light agent rules" ;;
        .agents/* | .claude/* | .codex/* | .agent-scopes.toml | skills-lock.json | .serena/*) echo "1 light agent setup" ;;
        scripts/dev/*) echo "1 light a dev machine script" ;;
        testing/* | */src/*Test/* | */src/test/* | *Test.kt) echo "1 light tests" ;;
        spikes/* | .gitignore | .gitattributes | .antigravityignore | .pr_agent.toml | LICENSE) echo "1 light repository files" ;;
        .agent-delegate/* | .github/ISSUE_TEMPLATE/* | .github/*.md | docs/* | *.md) echo "0 skip documentation" ;;
        *) echo "2 standard code" ;;
    esac
}


# consider <path> <rank> <tier> <why...>: the path decides when its rank is the highest so far
consider() {
    p=$1
    shift
    [ "$1" -gt "$rank" ] || return 0
    rank=$1 tier=$2
    shift 2
    reason="$p: $*"
}

# classify: rank, tier and reason of $diff. paths holds the paths of the diff, both sides of a rename, then the string resources whose
# placeholders changed, marked "placeholders <path>", the files whose changed lines are all harmless (above), marked "harmless <path>",
# both sides of a move with no change, marked "moved <path>", and "unreadable" for a diff it cannot read. A string's placeholders are
# compared by its name, and a new string with a placeholder counts as a change, since its index may point past the arguments; plural
# items, which have no name, by the multiset of each file's removed and added items.
classify() {
    paths=$(printf '%s\n' "$diff" | awk '
        function holders(s,    out, list, n, i, j, t) {
            n = 0
            while (match(s, /%([0-9]+\$)?[a-zA-Z]/)) { list[++n] = substr(s, RSTART, RLENGTH); s = substr(s, RSTART + RLENGTH) }
            for (i = 2; i <= n; i++) for (j = i; j > 1 && list[j - 1] > list[j]; j--) { t = list[j]; list[j] = list[j - 1]; list[j - 1] = t }
            out = ""
            for (i = 1; i <= n; i++) out = out " " list[i]
            return out
        }
        # flush: the paths of the last file header, marked moved when git found the file moved with no change
        function flush() {
            if (pa == "") return
            if (pure) { print "moved " pa; if (pb != pa) print "moved " pb } else { print pa; if (pb != pa) print pb }
            pa = ""; pure = 0
        }
        function opened(f) { return open[f, "+"] != "" || open[f, "-"] != "" }
        /\033/ { unreadable = 1 }
        /[^ \t]/ { text = 1 }
        /^diff --git / {
            headers = 1
            flush()
            pure = 0
            if (NF != 4 || $3 !~ /^a\// || $4 !~ /^b\// || index($0, "\"")) { unreadable = 1; file = ""; strings = 0; kind = ""; next }
            a = substr($3, 3); b = substr($4, 3)
            pa = a; pb = b
            file = b; strings = (file ~ /\/values[^\/]*\/strings[^\/]*\.xml$/)
            kind = ""
            if (a == b && file ~ /^packaging\/.*\.metainfo\.xml$/) kind = "metainfo"
            else if (a == b && file ~ /^packaging\/.*\.desktop$/) kind = "desktop"
            else if (a == b && file ~ /\/build\.gradle\.kts$/ && file !~ /^(build-logic|extension-api)\//) kind = "dependencies"
            else if (a == b && file ~ /^docs\/adr\/[^\/]*\.md$/) kind = "adr"
            section = ""
            next
        }
        /^similarity index 100%$/ { pure = 1; next }
        kind != "" && /^(new|deleted) file mode / { changed[file] = 1; unsafe[file] = 1; next }
        /^(---|\+\+\+) / { next }
        # why: a block tag still open at an unchanged line or a new hunk wraps lines that are not release notes; an ADR hunk starts under
        # the heading git names in its header, and a heading among its unchanged lines moves it on
        kind != "" && /^@@/ {
            if (kind == "metainfo" && opened(file)) unsafe[file] = 1
            if (kind == "adr") { section = $0; sub(/^@@ [^@]* @@ ?/, "", section) }
            next
        }
        kind != "" && /^ / {
            if (kind == "metainfo" && opened(file)) unsafe[file] = 1
            if (kind == "adr" && substr($0, 2) ~ /^ *#/) section = substr($0, 2)
            next
        }
        kind != "" && /^[-+]/ {
            line = substr($0, 2); changed[file] = 1
            if (line ~ /^[ \t]*$/) next
            if (kind == "metainfo") {
                # why: release entries and text only; a tag with any other name (releases, launchable, url, content_rating, provides)
                # stays deep. A block tag on its own line must open and close in order on the same side of the diff (END), so a lone
                # </description> or a removed <description> that leaves its text outside it is not skip
                if (line ~ /^[ \t]*<release [^<>]*\/>[ \t]*$/) next
                if (line ~ /^[ \t]*<(release [^<>]*|(description|ul|ol)( xml:lang="[^"<>]*")?)>[ \t]*$/) {
                    t = line; sub(/^[ \t]*</, "", t); sub(/[ >].*/, "", t)
                    open[file, substr($0, 1, 1)] = open[file, substr($0, 1, 1)] " " t
                    next
                }
                if (line ~ /^[ \t]*<\/(release|description|ul|ol)>[ \t]*$/) {
                    t = line; sub(/^[ \t]*<\//, "", t); sub(/>.*/, "", t)
                    s = open[file, substr($0, 1, 1)]
                    n = length(s) - length(t) - 1
                    if (n < 0 || substr(s, n + 1) != " " t) unsafe[file] = 1; else open[file, substr($0, 1, 1)] = substr(s, 1, n)
                    next
                }
                if (line ~ /^[ \t]*<(p|li)( xml:lang="[^"<>]*")?>[^<>]*<\/(p|li)>[ \t]*$/) next
                if (line ~ /^[ \t]*<(name|summary|developer_name|caption|keyword) xml:lang="[^"<>]*">[^<>]*<\/(name|summary|developer_name|caption|keyword)>[ \t]*$/) next
            } else if (kind == "desktop") {
                if (line ~ /^(Name|GenericName|Comment|Keywords)\[[A-Za-z_@.]+\]=/) next
            } else if (kind == "dependencies") {
                # why: a declaration from the version catalog or another module; a plugin, a platform, detekt or kover plugins and any
                # other build line stay deep
                if (line ~ /^[ \t]*(api|implementation|compileOnly|runtimeOnly|testImplementation|testCompileOnly|testRuntimeOnly|androidTestImplementation|debugImplementation)\(((libs|projects)\.[A-Za-z0-9_.]+|project\("[A-Za-z0-9_:.-]+"\))\)[ \t]*$/) next
            } else if (kind == "adr") {
                # why: text under a heading other than the decision; the title, the status line and any heading stay deep
                if (line !~ /^ *#/ && line !~ /^Status:/ && section ~ /^## / && section !~ /^## Decision/) next
            }
            unsafe[file] = 1
            next
        }
        strings && /^[-+]/ {
            side = substr($0, 1, 1); line = substr($0, 2)
            if (match(line, /name="[^"]*"/)) {
                key = file SUBSEP substr(line, RSTART + 6, RLENGTH - 7)
                if (side == "-") old[key] = holders(line); else new[key] = holders(line)
            } else if (line ~ /<item/) {
                if (side == "-") olditems[file] = olditems[file] holders(line); else newitems[file] = newitems[file] holders(line)
            }
        }
        END {
            flush()
            if (unreadable || (text && !headers)) print "unreadable"
            for (key in old) if ((key in new) && old[key] != new[key]) { split(key, k, SUBSEP); bad[k[1]] = 1 }
            for (key in new) if (!(key in old) && new[key] != "") { split(key, k, SUBSEP); bad[k[1]] = 1 }
            for (f in olditems) if (holders(olditems[f]) != holders(newitems[f])) bad[f] = 1
            for (f in newitems) if (holders(olditems[f]) != holders(newitems[f])) bad[f] = 1
            for (f in bad) print "placeholders " f
            for (key in open) if (open[key] != "") { split(key, k, SUBSEP); unsafe[k[1]] = 1 }
            for (f in changed) if (!(f in unsafe)) print "harmless " f
        }')

    placeholders=$(printf '%s\n' "$paths" | sed -n 's/^placeholders //p')
    harmless=$(printf '%s\n' "$paths" | sed -n 's/^harmless //p')
    rank=-1 tier=skip reason="nothing to review"
    if printf '%s\n' "$paths" | grep -qx unreadable; then rank=2 tier=standard reason="the diff: it cannot be read, so it counts as code"; fi
    for path in $(printf '%s\n' "$paths" | grep -v -e '^placeholders ' -e '^harmless ' -e '^moved ' -e '^unreadable$' || true); do
        # shellcheck disable=SC2046 # tier_of prints the rank, the tier and the reason as words
        consider "$path" $(tier_of "$path")
    done
    for path in $(printf '%s\n' "$paths" | sed -n 's/^moved //p'); do
        # why: a move with no change is light, since where a resource or a source set file sits can still change what ships, and deep
        # where the place itself is the setup (a workflow, a hook, the build)
        found=$(tier_of "$path")
        [ "${found%% *}" = 3 ] || found="1 light a move with no change"
        # shellcheck disable=SC2086 # the rank, the tier and the reason as words
        consider "$path" $found
    done
}

rank_of() {
    case $1 in skip) echo 0 ;; light) echo 1 ;; deep) echo 3 ;; *) echo 2 ;; esac
}
tier_named() {
    case $1 in 0) echo skip ;; 1) echo light ;; 3) echo deep ;; *) echo standard ;; esac
}
agent_of() {
    case $1 in skip) echo '' ;; standard) echo reviewer ;; *) echo "reviewer-$1" ;; esac
}

classify
review=$tier
since=''
if [ -n "$head" ] && [ "$tier" != skip ]; then
    # why: the last review by the author's account (the reviewer posts as that account) at the pull request's tier or above covers
    # everything up to the commit its verdict line names, so this round needs only the tier of what came after it. The commit GitHub
    # attaches to a review is the head when it was posted, which a push during the review moves past what the reviewer read, so a
    # verdict that names no commit anchors nothing
    reviewed=$(printf '%s' "$info" | jq -r '.author.login as $me | .reviews[]? | select(.author.login == $me and .state != "DISMISSED")
        | (.body | split("\n")[0]) as $v | select($v | startswith("Verdict: "))
        | ([$v | scan("commit ([0-9a-f]{7,40})")] | .[0][0]) as $c | select($c != null)
        | "\($c) \([$v | scan("tier ([a-z]+)")] | .[0][0] // "standard")"' 2> /dev/null) || reviewed=''
    # shellcheck disable=SC2086 # commit and tier pairs, as words
    set -- $reviewed
    while [ $# -ge 2 ]; do
        [ "$(rank_of "$2")" -lt "$rank" ] || since=$1
        shift 2
    done
    [ -z "$since" ] || since=$(git rev-parse -q --verify "$since^{commit}" 2> /dev/null) || since=''
    # why: the round reads only the paths the diff header names, so a diff it could not read in full gets no lighter round
    if printf '%s\n' "$paths" | grep -qx unreadable; then since=''; fi
    if [ -n "$since" ] && [ "$since" != "$head" ] && git merge-base --is-ancestor "$since" "$head" 2> /dev/null; then
        full=$rank full_tier=$tier full_reason=$reason
        # why: only the paths the pull request changes, so a merge of its base after the review brings in no one else's change
        mine=$(printf '%s\n' "$paths" | sed -e '/^placeholders /d' -e '/^harmless /d' -e '/^unreadable$/d' -e 's/^moved //' | sort -u)
        diff=''
        # shellcheck disable=SC2086 # one path per word; a path with a space makes the diff unreadable above, so none reaches here
        [ -z "$mine" ] || diff=$(GIT_LITERAL_PATHSPECS=1 git_diff "$since" "$head" -- $mine)
        classify
        [ "$rank" -ge 1 ] || rank=1
        [ "$rank" -le "$full" ] || rank=$full
        review=$(tier_named "$rank")
        rank=$full tier=$full_tier reason=$full_reason
    else
        since=''
    fi
fi

echo "tier=$tier"
echo "agent=$(agent_of "$review")"
echo "reason=$reason"
echo "review=$review"
[ -z "$since" ] || echo "since=$since"

if [ -z "$no_label" ] && [ -n "$label" ]; then
    others=$(for t in skip light standard deep; do [ "$t" = "$tier" ] || printf 'review:%s,' "$t"; done)
    # why: the label only shows the tier in the pull request list; finish.sh recomputes it, so a missing label never blocks
    gh pr edit "$label" --remove-label "${others%,}" --add-label "review:$tier" > /dev/null 2>&1 ||
        echo "review-tier.sh: could not label #$label review:$tier (gh label create review:$tier)" >&2
fi
