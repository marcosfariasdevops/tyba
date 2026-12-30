#!/usr/bin/env python3
"""Compose and Compose Multiplatform convention checks that source text decides.

Each finding carries the rule ID from references/conventions.md:
  NAME-01     `@Composable` function returning Unit named in lowerCamelCase
  NAME-03     `@Composable` function returning a value named in PascalCase
  NAME-04     value-returning `@Composable` that calls `remember` but is not named `remember...`
              (a state reader is skipped: one that reads a composition local, collects
              a flow, reads `.value`, delegates to remembered state, runs an effect, or reads
              a platform state such as `isSystemInDarkTheme`)
  API-02      public Unit composable (PascalCase) with no `Modifier` parameter (previews exempt)
  API-03      the `Modifier` parameter is not named `modifier`
  API-04      the `modifier` parameter of a non-private composable does not
              default to exactly `Modifier` (a declaration without a body, such
              as an interface or abstract member, cannot have defaults: skipped)
  API-05      more than one `Modifier` parameter
  API-07      a `Modifier.` chain ends in `.then(modifier)`: the received modifier must come first
  PREVIEW-02  `@Preview` function whose name does not end in `Preview`
  STRUCT-02   `commonMain` file importing android, java.awt, javax.swing or iOS `platform.` code
  STRUCT-06   package declaration does not match the directory under `kotlin/` or `java/`
  STATE-05    `mutableStateOf` / `mutableStateListOf` / `mutableStateMapOf` in a composable
              body outside a `remember` / `rememberSaveable` call
  STATE-07    `.collectAsState(` in an `androidMain` file
  STATE-08    `.collectAsState(` in a `commonMain` file

Test source sets are skipped. A function with an expression body and no declared
return type has an undecidable return type; the name checks skip it unless the
body starts with `remember`.

    conventions.py [paths...]
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import kt

MODS = r"(?:public|private|internal|protected|inline|suspend|override|open|abstract|final|actual|expect|tailrec|operator|infix|external)"
ANN = r"@[\w.]+(?::[\w.]+)?(?:\((?:[^()]|\([^()]*\))*\))?"
FUN = re.compile(
    r"^[ \t]*(?P<head>(?:(?:" + ANN + r"|" + MODS + r")\s*)*)\bfun\s+(?:<[^<>]*(?:<[^<>]*>[^<>]*)*>\s*)?"
    r"(?P<recv>(?:[\w.<>?*, ]*\.)?)(?P<name>\w+)\s*\(",
    re.M,
)
TAIL = re.compile(r"\s*(?::[ \t]*(?P<ret>[^{=\n]*?))?\s*(?P<kind>[{=])")
PARAM = re.compile(r"(?:@\w+(?:\([^)]*\))?\s*)*(?:(?:vararg|noinline|crossinline)\s+)*(\w+)\s*:\s*(.*)", re.S)
COMPOSABLE = re.compile(r"@(?:[\w.]*\.)?Composable\b")
PREVIEW = re.compile(r"@(?:[\w.]*\.)?Preview\w*")
MODIFIER_TYPE = re.compile(r"(?:androidx\.compose\.ui\.)?Modifier\??")
REMEMBER_CALL = re.compile(r"\bremember(?:Saveable)?\s*(?:<[^<>]*>)?\s*[({]")
STATE_READ = re.compile(r"\bLocal\w+\s*\.\s*current\b|\bcollectAs\w*State\w*\s*[(<]|\.\s*value\b|\bderivedStateOf\b|\bby\s+remember\w*\b"
                        r"|\b(?:LaunchedEffect|DisposableEffect|SideEffect|produceState)\s*[({]"
                        r"|\b(?:isSystemInDarkTheme|stringResource|pluralStringResource|currentWindowAdaptiveInfo)\s*\(")
STATE_OF = re.compile(r"\bmutableState(?:Of|ListOf|MapOf)\s*(?:<[^()]*?>)?\s*\(")
UNIT = {"Unit", "Unit?", "Nothing"}
CHAIN_SEG = re.compile(r"\s*\??\.\s*(\w+)\s*(?:<[^<>]*>)?")
COMMON_BAD_IMPORT = re.compile(r"^[ \t]*import\s+(?:android\.|androidx\.activity\b|java\.awt\b|javax\.swing\b|platform\.)", re.M)
SOURCE_PATH = re.compile(r"/src/[^/]+/(?:kotlin|java)/(?:(.*)/)?[^/]+\.kt$")


def parse_params(inner):
    """[(name, type, default or None)] of a parameter list."""
    out = []
    for _, arg in kt.split_args(inner):
        m = PARAM.match(arg)
        if not m:
            continue
        rest, depth, cut = m.group(2), 0, None
        for i, c in enumerate(rest):
            if c in "([{":
                depth += 1
            elif c in ")]}":
                depth -= 1
            elif c == "=" and depth == 0 and rest[i - 1:i] not in "=!<>" and rest[i + 1:i + 2] != "=":
                cut = i
                break
        typ = (rest if cut is None else rest[:cut]).strip()
        default = None if cut is None else rest[cut + 1:].strip()
        out.append((m.group(1), typ, default))
    return out


def expr_end(text, start):
    """End of an expression body: first newline at depth 0 not followed by a continuation."""
    depth, n = 0, len(text)
    for i in range(start, n):
        c = text[i]
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth < 0:
                return i
        elif c == "\n" and depth == 0:
            m = re.compile(r"\s*(\S)").match(text, i)
            if not m or not (m.group(1) in ".?:+-*/&|" or text.startswith("else", m.start(1))):
                return i
    return n


def callee_before(prefix):
    m = re.search(r"(\w+)\s*(?:<[^<>]*>)?\s*$", prefix)
    return m.group(1) if m else ""


def in_remember(body, pos):
    """True when `pos` sits inside the arguments or trailing lambda of a `remember*` call."""
    stack, last_close = [], None
    for i in range(pos):
        c = body[i]
        if c in "([{":
            if c == "{" and last_close and body[last_close[0]:i].strip() == "":
                name = last_close[1]
            else:
                name = callee_before(body[:i])
            stack.append((c, name))
        elif c in ")]}" and stack:
            o, name = stack.pop()
            if o == "(":
                last_close = (i + 1, name)
    return any(name.startswith("remember") for _, name in stack)


def modifier_chains(body):
    """Yield (offset, [(name, args)]) for each `Modifier.a().b()` chain."""
    for m in re.finditer(r"(?<![\w.])Modifier\s*\.", body):
        pos, segs = m.start() + len("Modifier"), []
        while True:
            mm = CHAIN_SEG.match(body, pos)
            if not mm:
                break
            pos = mm.end()
            args = None
            if body[pos:pos + 1] == "(":
                args, pos = kt.call_args(body, pos)
            lam = re.compile(r"[ \t]*\{").match(body, pos)
            if lam:
                _, pos = kt.call_args(body, lam.end() - 1)
            segs.append((mm.group(1), args))
        yield m.start(), segs


def check_function(report, path, text, m):
    head, name = m.group("head"), m.group("name")
    if not COMPOSABLE.search(head):
        return
    line = kt.line_of(text, m.start("name"))
    inner, after = kt.call_args(text, m.end() - 1)
    params = parse_params(inner)
    tail = TAIL.match(text, after)
    ret = kind = None
    body, body_start = "", after
    if tail:
        ret = (tail.group("ret") or "").split(" where ")[0].strip() or None
        kind = tail.group("kind")
        if kind == "{":
            body, _ = kt.call_args(text, tail.end() - 1)
            body_start = tail.end()
        else:
            body_start = tail.end()
            body = text[body_start:expr_end(text, body_start)]
    # unit: True / False / None (undecidable)
    if ret is not None:
        unit = ret in UNIT
    elif kind == "{":
        unit = True
    elif kind == "=" and re.match(r"\s*remember\w*\s*[({<]", body):
        unit = False
    else:
        unit = None
    preview = bool(PREVIEW.search(head))
    low, pascal = name[0].islower(), name[0].isupper()

    if unit is True and low and not name.startswith("remember"):
        report.add(path, line, "NAME-01", f"`{name}` returns Unit; name it in PascalCase")
    if unit is False and pascal:
        report.add(path, line, "NAME-03", f"`{name}` returns a value; name it in camelCase")
    if unit is False and not name.startswith("remember") and REMEMBER_CALL.search(body) \
            and not STATE_READ.search(body):
        report.add(path, line, "NAME-04", f"`{name}` returns a value and calls `remember`; prefix it with `remember`")

    mods = [(n, d) for n, t, d in params if MODIFIER_TYPE.fullmatch(t)]
    names = [n for n, _ in mods]
    public = not re.search(r"\b(?:private|internal|protected)\b", head)
    if (unit is True or (unit is None and pascal)) and pascal and public and not mods and not preview \
            and "override" not in head and tail:
        report.add(path, line, "API-02", f"public composable `{name}` has no `Modifier` parameter")
    if mods and not preview:
        main = "modifier" if "modifier" in names else names[0]
        if "modifier" not in names:
            report.add(path, line, "API-03", f"`Modifier` parameter `{main}` must be named `modifier`")
        default = dict(mods)[main]
        inherits = re.search(r"\b(?:override|actual)\b", head)  # defaults live on the overridden declaration
        private = re.search(r"\bprivate\b", head)  # a required modifier makes each private call site place it
        if tail and not inherits and not private and (default is None or default.strip() != "Modifier"):
            report.add(path, line, "API-04", f"`{main}` must default to `Modifier`")
        if len(mods) > 1:
            report.add(path, line, "API-05", f"`{name}` takes {len(mods)} `Modifier` parameters: {', '.join(names)}")
        if "modifier" in names and body:
            for off, segs in modifier_chains(body):
                if any(i > 0 and n == "then" and a and re.match(r"\s*modifier\b(?!\s*=)", a) for i, (n, a) in enumerate(segs)):
                    report.add(path, kt.line_of(text, body_start + off), "API-07",
                               "received `modifier` is appended after other modifiers; start the chain with `modifier`")
    if preview and not name.endswith("Preview"):
        report.add(path, line, "PREVIEW-02", f"preview `{name}` should end in `Preview`")
    if body:
        for sm in STATE_OF.finditer(body):
            if not in_remember(body, sm.start()):
                report.add(path, kt.line_of(text, body_start + sm.start()), "STATE-05",
                           f"`{sm.group(0).rstrip('(').strip()}` in `{name}` is not wrapped in `remember`")


def endswith(whole, tail):
    return len(tail) <= len(whole) and whole[len(whole) - len(tail):] == tail


def check_package(report, path, text):
    m = SOURCE_PATH.search("/" + path.replace(os.sep, "/").lstrip("/"))
    if not m:
        return
    directory = [p for p in (m.group(1) or "").split("/") if p]
    pm = re.search(r"^[ \t]*package\s+([\w.`]+)", text, re.M)
    package = pm.group(1).replace("`", "").split(".") if pm else []
    if endswith(directory, package) or endswith(package, directory):
        return
    line = kt.line_of(text, pm.start(1)) if pm else 1
    report.add(path, line, "STRUCT-06", f"package `{'.'.join(package) or '(none)'}` does not match directory `{'/'.join(directory)}`")


def scan(paths):
    report = kt.Report()
    for path in kt.kotlin_files(paths):
        if kt.is_test(path):
            continue
        with open(path, encoding="utf-8", errors="replace") as f:
            text = kt.strip(f.read())
        sset = kt.source_set(path)
        check_package(report, path, text)
        if sset == "commonMain":
            for m in COMMON_BAD_IMPORT.finditer(text):
                report.add(path, kt.line_of(text, m.start()), "STRUCT-02",
                           f"commonMain imports platform code: `{m.group(0).strip()}`")
        if sset in ("androidMain", "commonMain"):
            rule, where = ("STATE-07", "on Android") if sset == "androidMain" else ("STATE-08", "in shared code")
            for m in re.finditer(r"\.collectAsState\s*(?:<[^()]*?>)?\s*\(", text):
                report.add(path, kt.line_of(text, m.start()), rule, f"use `collectAsStateWithLifecycle()` {where}")
        if "Composable" in text:
            for m in FUN.finditer(text):
                check_function(report, path, text, m)
    report.findings = sorted(set(report.findings))
    return report


def main(argv):
    return scan(kt.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
