import io
import os
import sys
import tempfile
from contextlib import redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))


def project(files):
    """Write {relative path: text} into a temp dir; return its path."""
    root = tempfile.mkdtemp()
    for rel, text in files.items():
        path = os.path.join(root, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
    return root


def run(module, args):
    out = io.StringIO()
    with redirect_stdout(out):
        code = module.main(args)
    return code, out.getvalue()
