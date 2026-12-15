#!/bin/sh
# Decides which model review a pull request gets, from the paths its diff touches (#998), so every tool and finish.sh read the same
# answer: skip (docs other than ADRs, READMEs, string resources whose placeholders stay the same), light (agent rules, skills, dev
# machine scripts, tests only), standard (code, and any path it does not know) or deep (decisions, formats, build, gate and release
# setup, security). The highest tier of any path wins. A string resource whose placeholders change counts as code, since a wrong
# placeholder crashes the app at run time. A packaging file whose changed lines are only release notes or translated text (the
# metainfo's <release> entries, description text and xml:lang lines, the desktop file's Name[ll]= lines) is skip, so a translation
# or hand-written release notes are not deep (#1082); any other line of those files, or a tag left unclosed, keeps them deep.
# Prints three lines: tier=<tier>, agent=<the reviewer agent to run, empty for skip> and reason=<the deciding path>: <why>. A diff it
# cannot read (colour, a quoted path or one with a space, no diff header, an empty pull request diff) counts as code.
# Usage: sh scripts/dev/review-tier.sh [--label <n>] <git range> | -   (-: a unified diff on stdin)
#        sh scripts/dev/review-tier.sh --pr <n>   (gh pr diff)
# --pr and --label label pull request <n> review:<tier>, which only warns when it fails
set -euf

usage() {
    echo "usage: $0 [--label <n>] <git range> | - | --pr <n>" >&2
    exit 2
}
pr=''
label=''
source=''
while [ $# -gt 0 ]; do
    case $1 in
        --pr) pr=$2 label=$2; shift 2 ;;
        --label) label=$2; shift 2 ;;
        *) [ -z "$source" ] || usage; source=$1; shift ;;
    esac
done
if [ -n "$pr" ]; then
    # why: gh colours its output when the environment forces a terminal, and a coloured header would read as no path at all
    diff=$(gh pr diff "$pr" --color=never) || { echo "review-tier.sh: cannot read the diff of #$pr" >&2; exit 1; }
    # why: a pull request always changes something, so an empty diff means GitHub did not answer it
    [ -n "$diff" ] || diff="unreadable: empty"
elif [ "$source" = - ]; then
    diff=$(cat)
elif [ -n "$source" ]; then
    diff=$(git diff --no-color --no-ext-diff --no-renames --src-prefix=a/ --dst-prefix=b/ "$source")
else
    usage
fi

# The paths of the diff, both sides of a rename, then the string resources whose placeholders changed, marked "placeholders <path>",
# the packaging files whose changed lines are all harmless (above), marked "harmless <path>", and
# "unreadable" for a diff it cannot read. A string's placeholders are compared by its name, and a new string with a placeholder
# counts as a change, since its index may point past the arguments; plural items, which have no name, by the multiset of each
# file's removed and added items.
paths=$(printf '%s\n' "$diff" | awk '
    function holders(s,    out, list, n, i, j, t) {
        n = 0
        while (match(s, /%([0-9]+\$)?[a-zA-Z]/)) { list[++n] = substr(s, RSTART, RLENGTH); s = substr(s, RSTART + RLENGTH) }
        for (i = 2; i <= n; i++) for (j = i; j > 1 && list[j - 1] > list[j]; j--) { t = list[j]; list[j] = list[j - 1]; list[j - 1] = t }
        out = ""
        for (i = 1; i <= n; i++) out = out " " list[i]
        return out
    }
    /\033/ { unreadable = 1 }
    /[^ \t]/ { text = 1 }
    /^diff --git / {
        headers = 1
        if (NF != 4 || $3 !~ /^a\// || $4 !~ /^b\// || index($0, "\"")) { unreadable = 1; file = ""; strings = 0; kind = ""; next }
        a = substr($3, 3); b = substr($4, 3)
        print a; if (b != a) print b
        file = b; strings = (file ~ /\/values[^\/]*\/strings[^\/]*\.xml$/)
        kind = ""
        if (a == b && file ~ /^packaging\/.*\.metainfo\.xml$/) kind = "metainfo"
        else if (a == b && file ~ /^packaging\/.*\.desktop$/) kind = "desktop"
        next
    }
    /^(---|\+\+\+) / { next }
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

# tier_of <path>: "<rank> <tier> <why>", rank 0 to 3
tier_of() {
    case " $(printf '%s' "$placeholders" | tr '\n' ' ') " in *" $1 "*) echo "2 standard a string's placeholders changed"; return ;; esac
    case " $(printf '%s' "$harmless" | tr '\n' ' ') " in
        *" $1 "*) echo "0 skip release notes or translations"; return ;;
    esac
    case $1 in
        docs/adr/*) echo "3 deep a decision (ADR)" ;;
        extension-api/*) echo "3 deep the versioned extension API (ADR 0004)" ;;
        */schemas/*.json | *Migration*.kt) echo "3 deep a Room schema or migration" ;;
        build-logic/* | *build.gradle.kts | settings.gradle.kts | gradle/* | gradle.properties | .editorconfig) echo "3 deep the build setup" ;;
        .github/workflows/* | .github/actions/* | scripts/ci/* | scripts/check/* | scripts/hooks/* | config/* | .gitleaks.toml) echo "3 deep the gate" ;;
        # why: the release workflow runs these with the signing secrets and a token that writes the release
        scripts/release/* | scripts/package/*) echo "3 deep the release and packaging scripts" ;;
        scripts/dev/finish.sh | scripts/dev/pr.sh | scripts/dev/review-tier.sh) echo "3 deep the review and merge scripts" ;;
        .claude/hooks/* | .claude/settings.json | .codex/hooks.json | .agents/roles/*) echo "3 deep the agent guards and roles" ;;
        packaging/* | */AndroidManifest.xml) echo "3 deep the sandbox and permissions" ;;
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

rank=-1 tier=skip reason="nothing to review"
if printf '%s\n' "$paths" | grep -qx unreadable; then rank=2 tier=standard reason="the diff: it cannot be read, so it counts as code"; fi
for path in $(printf '%s\n' "$paths" | grep -v -e '^placeholders ' -e '^harmless ' -e '^unreadable$' || true); do
    # shellcheck disable=SC2046 # tier_of prints the rank, the tier and the reason as words
    set -- $(tier_of "$path")
    [ "$1" -gt "$rank" ] || continue
    rank=$1 tier=$2
    shift 2
    reason="$path: $*"
done

case $tier in
    skip) agent='' ;;
    standard) agent=reviewer ;;
    *) agent=reviewer-$tier ;;
esac
echo "tier=$tier"
echo "agent=$agent"
echo "reason=$reason"

if [ -n "$label" ]; then
    others=$(for t in skip light standard deep; do [ "$t" = "$tier" ] || printf 'review:%s,' "$t"; done)
    # why: the label only shows the tier in the pull request list; finish.sh recomputes it, so a missing label never blocks
    gh pr edit "$label" --remove-label "${others%,}" --add-label "review:$tier" > /dev/null 2>&1 ||
        echo "review-tier.sh: could not label #$label review:$tier (gh label create review:$tier)" >&2
fi
