"""Read Flatpak manifests: JSON (with the `//` and `/* */` comments
flatpak-builder accepts) and the block YAML they are written in.

PyYAML is used when it is installed. Otherwise a small reader handles what
manifests use: block mappings and sequences, plain, single- and double-quoted
scalars, `|` and `>` block scalars, one-line flow `[...]` and `{...}`, and
comments. Anchors, aliases and tags are not supported; a document that needs
them raises ValueError."""

import json
import re


def load(text, yaml_file):
    return load_yaml(text) if yaml_file else load_json(text)


def load_json(text):
    try:
        return json.loads(text)
    except ValueError:
        return json.loads(strip_json_comments(text))


def strip_json_comments(text):
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if c == '"':
            j = i + 1
            while j < n and text[j] != '"':
                j += 2 if text[j] == "\\" else 1
            out.append(text[i:j + 1])
            i = j + 1
        elif text.startswith("//", i):
            while i < n and text[i] != "\n":
                i += 1
        elif text.startswith("/*", i):
            j = text.find("*/", i + 2)
            out.append("\n" * text.count("\n", i, j if j >= 0 else n))
            i = n if j < 0 else j + 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def load_yaml(text):
    try:
        import yaml  # noqa: PLC0415  (optional dependency)
    except ImportError:
        return Reader(text).document()
    return yaml.safe_load(text)


def strip_comment(s):
    """`s` without a trailing ` # comment` outside quotes."""
    quote = None
    for i, c in enumerate(s):
        if quote:
            if c == quote:
                quote = None
        elif c in "'\"" and (i == 0 or s[i - 1] in " \t[{,:-"):
            quote = c
        elif c == "#" and (i == 0 or s[i - 1] in " \t"):
            return s[:i].rstrip()
    return s.rstrip()


def split_key(s):
    """(key, rest) when `s` is `key: rest` or `key:`, else None."""
    if s.startswith(("'", '"')):
        q = s[0]
        j = s.find(q, 1)
        if j > 0 and s[j + 1:j + 2] == ":" and (len(s) == j + 2 or s[j + 2] in " \t"):
            return s[1:j], s[j + 2:].strip()
        return None
    m = re.match(r"([^\s#'\"\[\]{},][^#]*?)\s*:(?:\s+|$)(.*)$", s)
    if m and not s.startswith(("- ", "-\t")) and s != "-":
        return m.group(1), m.group(2).strip()
    return None


def scalar(s):
    s = s.strip()
    if s == "" or s in ("~", "null", "Null", "NULL"):
        return None
    if s.startswith('"'):
        return json.loads(s)
    if s.startswith("'"):
        return s[1:-1].replace("''", "'")
    if s.startswith(("[", "{")):
        return flow(s)
    if s in ("true", "True", "TRUE"):
        return True
    if s in ("false", "False", "FALSE"):
        return False
    if re.fullmatch(r"[-+]?\d+", s):
        return int(s)
    if re.fullmatch(r"[-+]?(\d+\.\d*|\.\d+)([eE][-+]?\d+)?", s):
        return float(s)
    if s.startswith(("&", "*", "!")):
        raise ValueError(f"unsupported YAML: {s}")
    return s


def flow(s):
    """A one-line flow sequence or mapping."""
    value, rest = flow_value(s.strip(), 0)
    if s.strip()[rest:].strip():
        raise ValueError(f"bad flow value: {s}")
    return value


def flow_value(s, i):
    while i < len(s) and s[i] in " \t":
        i += 1
    if s[i] in "[{":
        close = "]" if s[i] == "[" else "}"
        items, i = [], i + 1
        while True:
            while i < len(s) and s[i] in " \t,":
                i += 1
            if i >= len(s):
                raise ValueError(f"unclosed flow value: {s}")
            if s[i] == close:
                break
            if close == "]":
                v, i = flow_value(s, i)
                items.append(v)
            else:
                k, i = flow_value(s, i)
                while s[i] in " \t":
                    i += 1
                if s[i] != ":":
                    raise ValueError(f"bad flow mapping: {s}")
                v, i = flow_value(s, i + 1)
                items.append((k, v))
        return (items if close == "]" else dict(items)), i + 1
    if s[i] in "'\"":
        q, j = s[i], i + 1
        while j < len(s) and not (s[j] == q and (q == '"' and s[j - 1] != "\\" or q == "'")):
            j += 1
        return scalar(s[i:j + 1]), j + 1
    j = i
    while j < len(s) and s[j] not in ",]}" and not (s[j] == ":" and (j + 1 == len(s) or s[j + 1] in " \t")):
        j += 1
    return scalar(s[i:j]), j


class Reader:
    def __init__(self, text):
        self.raw = text.splitlines()
        self.lines = []  # (indent, content, index into raw)
        for idx, line in enumerate(self.raw):
            if line.strip() in ("---", "...") or not line.strip() or line.lstrip().startswith("#"):
                continue
            if "\t" in line[: len(line) - len(line.lstrip())]:
                raise ValueError(f"tab indentation on line {idx + 1}")
            self.lines.append([len(line) - len(line.lstrip(" ")), line.strip(), idx])

    def document(self):
        if not self.lines:
            return None
        value, i = self.block(0, self.lines[0][0])
        if i < len(self.lines):
            raise ValueError(f"unexpected content on line {self.lines[i][2] + 1}")
        return value

    def block(self, i, indent):
        content = self.lines[i][1]
        if content == "-" or content.startswith(("- ", "-\t")):
            return self.sequence(i, indent)
        if split_key(strip_comment(content)) is not None:
            return self.mapping(i, indent)
        return self.inline(i, strip_comment(content), indent)

    def sequence(self, i, indent):
        out = []
        while i < len(self.lines) and self.lines[i][0] == indent and (self.lines[i][1] == "-" or self.lines[i][1].startswith(("- ", "-\t"))):
            rest = self.lines[i][1][1:].lstrip()
            if not strip_comment(rest):
                if i + 1 < len(self.lines) and self.lines[i + 1][0] > indent:
                    v, i = self.block(i + 1, self.lines[i + 1][0])
                else:
                    v, i = None, i + 1
            elif rest.startswith(("- ", "-\t")) or rest == "-" or split_key(strip_comment(rest)) is not None:
                # a nested mapping or sequence starts at the item's own column
                self.lines[i] = [indent + len(self.lines[i][1]) - len(rest), rest, self.lines[i][2]]
                v, i = self.block(i, self.lines[i][0])
            else:
                v, i = self.inline(i, strip_comment(rest), indent)
            out.append(v)
        return out, i

    def mapping(self, i, indent):
        out = {}
        while i < len(self.lines) and self.lines[i][0] == indent:
            content = strip_comment(self.lines[i][1])
            kv = split_key(content)
            if kv is None:
                break
            key, rest = kv
            if rest == "":
                nxt = self.lines[i + 1] if i + 1 < len(self.lines) else None
                if nxt and (nxt[0] > indent or (nxt[0] == indent and (nxt[1] == "-" or nxt[1].startswith(("- ", "-\t"))))):
                    out[key], i = self.block(i + 1, nxt[0])
                else:
                    out[key], i = None, i + 1
            else:
                out[key], i = self.inline(i, rest, indent)
        return out, i

    def inline(self, i, rest, indent):
        """A value that starts on line i after `key:` or `- `."""
        if re.fullmatch(r"[|>][-+]?\d?", rest):
            return self.block_scalar(i, rest, indent)
        if rest.startswith(("'", '"')) and not self.closed(rest):
            parts, j = [rest], i
            while not self.closed(" ".join(parts)) and j + 1 < len(self.lines):
                j += 1
                parts.append(self.lines[j][1])
            return scalar(strip_comment(" ".join(parts))), j + 1
        return scalar(rest), i + 1

    @staticmethod
    def closed(s):
        q = s[0]
        j = 1
        while j < len(s):
            if q == '"' and s[j] == "\\":
                j += 2
                continue
            if s[j] == q:
                if q == "'" and s[j + 1:j + 2] == "'":
                    j += 2
                    continue
                return True
            j += 1
        return False

    def block_scalar(self, i, header, indent):
        start = self.lines[i][2] + 1
        body, j = [], i + 1
        while j < len(self.lines) and self.lines[j][0] > indent:
            j += 1
        end = self.lines[j][2] if j < len(self.lines) else len(self.raw)
        raw = self.raw[start:end]
        while raw and not raw[-1].strip():
            raw.pop()
        pad = min((len(x) - len(x.lstrip(" ")) for x in raw if x.strip()), default=0)
        body = [x[pad:] for x in raw]
        text = ("\n" if header[0] == "|" else " ").join(body)
        if "-" not in header:
            text += "\n"
        return text, j
