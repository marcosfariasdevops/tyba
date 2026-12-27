"""Every rule carries the fields of references/FORMAT.md, and a usage rule says how to measure it and when to leave it."""

import re
import unittest
from pathlib import Path

REFERENCES = Path(__file__).resolve().parent.parent / "references"


def rules():
    for path in sorted(REFERENCES.glob("*.md")):
        if path.name == "FORMAT.md":
            continue
        for block in re.split(r"^### ", path.read_text(encoding="utf-8"), flags=re.M)[1:]:
            # why: the next group's "## " heading ends the last rule of a group
            yield block.split(":", 1)[0], re.split(r"^## ", block, flags=re.M)[0]


class Rules(unittest.TestCase):
    def test_every_rule_has_applies_level_and_source(self):
        found = list(rules())
        self.assertTrue(found)
        for rid, block in found:
            for field in ("Applies", "Level", "Source"):
                with self.subTest(rule=rid, field=field):
                    self.assertRegex(block, rf"(?m)^- {field}: \S")

    def test_every_usage_rule_has_measure_and_not_when(self):
        usage = [(rid, block) for rid, block in rules() if rid.startswith("AG-")]
        self.assertTrue(usage)
        for rid, block in usage:
            with self.subTest(rule=rid):
                self.assertRegex(block, r"(?m)^- Measure: \S")
                self.assertRegex(block, r"(?m)^\*\*Not when:\*\* \S")


if __name__ == "__main__":
    unittest.main()
