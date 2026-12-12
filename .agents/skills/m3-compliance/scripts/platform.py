#!/usr/bin/env python3
"""Component and per-platform checks (references/components.md, desktop.md).

  MENU-04    a `LazyColumn` inside a `DropdownMenu`
  MENU-06    a `DropdownMenu` given a fixed width outside 112..280.dp
  DIALOG-06  a dialog given a fixed width outside 280..560.dp
  SHEET-05   `sheetMaxWidth = Dp.Unspecified` (sheet stretched edge to edge)
  SNACK-04   `showSnackbar` with an action and a Short/Long duration
  TAB-01     the older `TabRow`/`ScrollableTabRow` instead of
             `PrimaryTabRow`/`SecondaryTabRow` (and the scrollable variants)
  TIP-01     an `IconButton` (or icon-only FAB) not inside `TooltipBox` /
             `TooltipArea` or a project composable that calls one; covers DESK-06, FAB-06 and MENU-08.
             A button with a `Text` in its content, or a `Text` beside it in
             the same block, already shows its name and is skipped (a known trade-off:
             a row's title beside its delete button also skips it).
  TIP-02     `enableUserInput = false` on a tooltip
  FAB-02     a FAB positioned by hand with `Modifier.align`/`offset`
  SIZE-01/02 a FAB or icon button given `Modifier.size` off its token sizes
  DESK-13    experimental `onPointerEvent` in `commonMain`
  DESK-11    a custom tap surface (`pointerInput` with `detectTapGestures`) with
             no `pointerHoverIcon`, `clickable` or `onClick` in its chain (desktop targets)
  DESK-14    in a desktop project that has scrollbars, a file with a primary
             vertical scroll (`LazyColumn`, `LazyVerticalGrid`,
             `LazyVerticalStaggeredGrid`, `verticalScroll`) and no scrollbar call (a
             project composable that calls `VerticalScrollbar` counts). Skipped:
             horizontal scrolls, scrolls inside a dialog, bottom sheet or menu, and a
             scroll with a `why:` comment on its line or in the comment block above it
  DESK-22    a `Window(` without `state =`
  DESK-26    a `Tray(` without an `isTraySupported` (or AWT `SystemTray.isSupported`)
             check in the project
  A desktop target is a `desktopMain`/`jvmMain` source set or file (`*.desktop.kt`,
  `*.jvm.kt`), or desktop-only API such as `Window(`, `ContextMenuArea`, a scrollbar,
  `MenuBar` or `pointerHoverIcon` anywhere, since Compose Multiplatform keeps most
  desktop UI in `commonMain`. Project-level findings (no file, no line):
  DESK-01    no context menu anywhere (`ContextMenuArea`, `ContextMenuDataProvider`,
             a secondary-button `onClick`)
  DESK-14    no `VerticalScrollbar` anywhere
  DESK-20    a `Window(` and no `MenuBar` anywhere
  DESK-23    a `Window(` and no minimum window size set anywhere

    platform.py [paths...]
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import kt

WIDTH = re.compile(r"\.\s*(?:width|requiredWidth|widthIn\s*\(\s*min\s*=)\s*\(?\s*(\d+(?:\.\d+)?)\s*\.\s*dp")
TOOLTIPS = ["TooltipBox", "TooltipArea"]
ICON_ONLY = ["IconButton", "FilledIconButton", "FilledTonalIconButton", "OutlinedIconButton", "IconToggleButton",
             "FilledIconToggleButton", "FilledTonalIconToggleButton", "OutlinedIconToggleButton", "MediumFloatingActionButton",
             "FloatingActionButton", "SmallFloatingActionButton", "LargeFloatingActionButton"]
DESKTOP_SETS = {"desktopMain", "jvmMain"}
DESKTOP_FILE = re.compile(r"\.(?:desktop|jvm)\.kt$")
DESKTOP_API = re.compile(r"\b(?:Window|DialogWindow|Tray|MenuBar|ContextMenuArea|ContextMenuDataProvider|VerticalScrollbar|HorizontalScrollbar"
                         r"|pointerHoverIcon|rememberWindowState|rememberDialogState)\s*[({]|\bapplication\s*\{")
CONTEXT_MENU = re.compile(r"\b(?:ContextMenuArea|ContextMenuDataProvider|contextMenu\w*|onSecondaryClick)\b|\bPointerButton\.Secondary\b")
SCROLLBARS = ["VerticalScrollbar", "HorizontalScrollbar"]
SCROLLING = re.compile(r"\b(?:LazyColumn|LazyVerticalGrid|LazyVerticalStaggeredGrid)\s*[({]|\.\s*verticalScroll\s*\(")
OVERLAYS = ["AlertDialog", "BasicAlertDialog", "Dialog", "DialogWindow", "ModalBottomSheet", "DropdownMenu", "ExposedDropdownMenu"]
WHY = re.compile(r"(?://|/\*).*\bwhy:")
COMMENT_LINE = re.compile(r"\s*(?://|/\*|\*)")
TAP_SURFACE = re.compile(r"\b(?:detectTapGestures|onTap|onDoubleTap|onLongPress|onPress)\b")
CLICKS = {"clickable", "combinedClickable", "toggleable", "selectable", "triStateToggleable", "onClick", "pointerHoverIcon"}
SIZED = re.compile(r"\.\s*(?:size|requiredSize)\s*\(\s*(\d+(?:\.\d+)?)\s*\.\s*dp\s*\)")
# Container sizes from the androidx Material 3 tokens (references/sizes.md).
TOKEN_SIZES = [
    ("SIZE-01", ("FloatingActionButton", "SmallFloatingActionButton", "LargeFloatingActionButton", "MediumFloatingActionButton"), {40, 56, 80, 96}),
    ("SIZE-02", ("IconButton", "FilledIconButton", "FilledTonalIconButton", "OutlinedIconButton", "IconToggleButton",
                 "FilledIconToggleButton", "FilledTonalIconToggleButton", "OutlinedIconToggleButton"), {32, 40, 56, 96, 136}),
]


def widths(args):
    return [float(x) for x in WIDTH.findall(args)]


TOP_LEVEL = re.compile(r"\n(?=(?:@|(?:internal|private|public|fun|val|var|class|object|data|sealed|enum)\b))")
CALL = re.compile(r"(?<![\w.])(\w+)\s*[({]")
LOCAL_CONTENT = re.compile(r"\bval\s+([a-z]\w*)\s*:\s*@Composable[^=\n]*=\s*\{")
FUN = re.compile(r"\bfun\s+(?:[\w.<>]+\.)?([A-Z]\w*)\s*\(")


def bodies(text):
    """(name, body_start, body_end) of each composable-style `fun Name(...)` whose body
    is a block right after the signature (`: Unit` at most) or an expression, and of each
    local `val name: @Composable ... = { ... }` content lambda."""
    for m in LOCAL_CONTENT.finditer(text):
        _, e = kt.call_args(text, m.end() - 1)
        yield m.group(1), m.end() - 1, e
    for m in FUN.finditer(text):
        _, j = kt.call_args(text, m.end() - 1)
        k = text.find("{", j)
        eq = re.match(r"\s*=", text[j:])
        if eq:  # an expression body runs to the next top-level declaration
            end = TOP_LEVEL.search(text, j + eq.end())
            yield m.group(1), j + eq.end(), end.start() if end else len(text)
        elif k >= 0 and re.fullmatch(r"\s*(?::\s*Unit\s*)?", text[j:k]):
            _, e = kt.call_args(text, k)
            yield m.group(1), k, e


def wrappers(text, inner):
    """Composables whose own body calls one of `inner`, so a call to them
    counts the same (a project's `Tip(label) { IconButton(...) }`)."""
    pattern = re.compile(r"\b(?:" + "|".join(inner) + r")\s*[({]")
    return [name for name, s, e in bodies(text) if pattern.search(text[s:e])]


def overlay_only(sources, overlay_names):
    """{path: [(start, end)]}: bodies of the project's composables that are called, and
    only from inside an overlay or from another such body (a dialog's `Body()` helper)."""
    spans = {p: [(s, e) for _, s, e, _ in kt.call_spans(t, overlay_names)] for p, t in sources.items()}
    funs = {}
    for p, t in sources.items():
        for name, s, e in bodies(t):
            funs.setdefault(name if name[0].isupper() else (p, name), []).append((p, s, e))
    sites = {}
    for p, t in sources.items():
        for m in CALL.finditer(t):
            key = m.group(1) if m.group(1)[0].isupper() else (p, m.group(1))  # a local lambda is its file's own
            if key in funs and not re.search(r"\bfun\s+(?:[\w.<>]+\.)?$", t[max(0, m.start() - 80):m.start()]):
                sites.setdefault(key, []).append((p, m.start()))
    inside = lambda p, off: any(s <= off < e for s, e in spans[p])  # noqa: E731
    only = set()
    changed = True
    while changed:
        changed = False
        for name, calls in sites.items():
            if name not in only and all(inside(p, o) for p, o in calls):
                only.add(name)
                for p, s, e in funs[name]:
                    spans[p].append((s, e))
                changed = True
    return spans


def beside_label(text, start, end):
    """True when a `Text` call sits at the top level of the block that holds the
    call spanning start..end, i.e. next to it rather than inside another call."""
    depth, open_at = 0, None
    for i in range(start - 1, -1, -1):
        c = text[i]
        if c in ")]}":
            depth += 1
        elif c in "([{":
            if depth == 0 and c == "{":
                open_at = i
                break
            depth = max(depth - 1, 0)
    if open_at is None:
        return False
    inner, _ = kt.call_args(text, open_at)
    top, depth = [], 0
    for c in inner:
        if c in "([{":
            top.append(c if depth == 0 else " ")
            depth += 1
        elif c in ")]}":
            depth -= 1
            top.append(c if depth == 0 else " ")
        else:
            top.append(c if depth == 0 or c == "\n" else " ")
    return bool(re.search(r"\bText\s*[({]", "".join(top)))


def primary_scrolls(text, raw, overlays):
    """Offsets of the vertical scrolls in `text` (comments stripped) that a desktop
    screen or pane should give a scrollbar: not inside an overlay, no `why:` comment
    on the line or in the comment block above it (read from `raw`, the same offsets).
    `overlays` are the spans of the dialog, sheet and menu calls and of the helpers only they call."""
    lines = raw.split("\n")
    found = []
    for m in SCROLLING.finditer(text):
        if any(s <= m.start() < e for s, e in overlays):
            continue
        n = kt.line_of(text, m.start()) - 1
        block = [lines[n]]
        while n > 0 and COMMENT_LINE.match(lines[n - 1]):
            n -= 1
            block.append(lines[n])
        if not any(WHY.search(ln) for ln in block):
            found.append(m.start())
    return found


def scan(paths):
    report = kt.Report()
    files = [p for p in kt.kotlin_files(paths) if not kt.is_test(p)]
    raws = {p: kt.read(p) for p in files}
    sources = {p: kt.strip(raws[p]) for p in files}
    every = "\n".join(sources.values())
    tooltips = TOOLTIPS + wrappers(every, TOOLTIPS)
    desktop = any(kt.source_set(p) in DESKTOP_SETS or DESKTOP_FILE.search(p) for p in files) or DESKTOP_API.search(every)
    scrollbars = SCROLLBARS + wrappers(every, SCROLLBARS)
    overlay_spans = overlay_only(sources, OVERLAYS + wrappers(every, OVERLAYS))
    has_scrollbars = re.search(r"\b(?:" + "|".join(scrollbars) + r")\s*[({]", every)
    for path, text in sources.items():
        line = lambda off: kt.line_of(text, off)  # noqa: E731
        tips = [(s, e) for _, s, e, _ in kt.call_spans(text, tooltips)]
        for name, s, e, args in kt.call_spans(text, ["DropdownMenu"]):
            if re.search(r"\bLazyColumn\s*[({]", args):
                report.add(path, line(s), "MENU-04", "LazyColumn inside DropdownMenu; build the menu from DropdownMenuItem")
            for w in widths(args.split("\n")[0]):
                if not 112 <= w <= 280:
                    report.add(path, line(s), "MENU-06", f"menu width {w:g}dp; keep 112..280dp")
        for name, s, e, args in kt.call_spans(text, ["AlertDialog", "BasicAlertDialog"]):
            for w in widths(args.split("\n")[0]):
                if not 280 <= w <= 560:
                    report.add(path, line(s), "DIALOG-06", f"dialog width {w:g}dp; keep 280..560dp")
        for m in re.finditer(r"\bsheetMaxWidth\s*=\s*Dp\.Unspecified", text):
            report.add(path, line(m.start()), "SHEET-05", "bottom sheet stretched to full width; keep sheetMaxWidth")
        for name, s, e, args in kt.call_spans(text, ["showSnackbar"], members=True):
            if "actionLabel" in args and re.search(r"SnackbarDuration\.(?:Short|Long)", args):
                report.add(path, line(s), "SNACK-04", "snackbar with an action times out; use SnackbarDuration.Indefinite")
        for m in re.finditer(r"(?<![\w.])(TabRow|ScrollableTabRow)\s*\(", text):
            report.add(path, line(m.start()), "TAB-01", f"{m.group(1)}; use PrimaryTabRow/SecondaryTabRow (or Primary/SecondaryScrollableTabRow)")
        for name, s, e, args in kt.call_spans(text, ICON_ONLY):
            if re.search(r"\bText\s*\(", args) or ("FloatingActionButton" not in name and beside_label(text, s, e)):
                continue
            if not any(ts <= s < te for ts, te in tips):
                report.add(path, line(s), "TIP-01", f"{name} without a tooltip; wrap it in TooltipBox with a PlainTooltip")
            if "FloatingActionButton" in name and re.search(r"\.\s*(?:align|offset)\s*\(", args.split("\n")[0]):
                report.add(path, line(s), "FAB-02", "FAB positioned by hand; pass it to Scaffold(floatingActionButton = ...)")
        for rule, names, allowed in TOKEN_SIZES:
            for name, s, e, args in kt.call_spans(text, list(names)):
                for v in SIZED.findall(args.split("\n")[0]):
                    if float(v) not in allowed:
                        report.add(path, line(s), rule, f"{name} sized {float(v):g}dp; token sizes are {', '.join(f'{x}dp' for x in sorted(allowed))}")
        for m in re.finditer(r"\benableUserInput\s*=\s*false", text):
            report.add(path, line(m.start()), "TIP-02", "tooltip input disabled; keep enableUserInput = true")
        if kt.source_set(path) == "commonMain":
            for m in re.finditer(r"\bonPointerEvent\s*\(", text):
                report.add(path, line(m.start()), "DESK-13", "experimental onPointerEvent in commonMain; use pointerInput")
        if desktop and kt.source_set(path) != "androidMain":
            for start, links in kt.modifier_chains(text):
                names = {n for n, _, _ in links}
                if not names & CLICKS and any(n == "pointerInput" and TAP_SURFACE.search(a) for n, a, _ in links):
                    report.add(path, line(start), "DESK-11", "custom tap surface without a pointer icon; add Modifier.pointerHoverIcon(PointerIcon.Hand)")
            primary = primary_scrolls(text, raws[path], overlay_spans[path]) if has_scrollbars else []
            if primary and not re.search(r"\b(?:" + "|".join(scrollbars) + r")\s*[({]", text):
                report.add(path, line(primary[0]), "DESK-14", "scrolling list without a scrollbar; add VerticalScrollbar or a project wrapper that does")
        if kt.source_set(path) in DESKTOP_SETS or kt.source_set(path) is None:
            for name, s, e, args in kt.call_spans(text, ["Window"]):
                if "onCloseRequest" in args and not re.search(r"\bstate\s*=", args.split("\n")[0]):
                    report.add(path, line(s), "DESK-22", "Window without state = rememberWindowState(...)")
            for name, s, e, args in kt.call_spans(text, ["Tray"]):
                if not re.search(r"\b(?:isTraySupported|SystemTray\.isSupported)\b", every):
                    report.add(path, line(s), "DESK-26", "Tray without an isTraySupported check")
    if desktop:
        windowed = re.search(r"\bWindow\s*\(", every)
        if not CONTEXT_MENU.search(every):
            report.add("", 0, "DESK-01", "desktop target has no context menus (ContextMenuArea)")
        if not has_scrollbars:
            report.add("", 0, "DESK-14", "desktop target has no scrollbars (VerticalScrollbar)")
        if windowed and not re.search(r"\bMenuBar\s*[({]", every):
            report.add("", 0, "DESK-20", "no MenuBar in the main Window")
        if windowed and not re.search(r"\b(?:minimumSize|minSize)\b", every):
            report.add("", 0, "DESK-23", "no minimum window size set")
    return report


def main(argv):
    return scan(kt.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
