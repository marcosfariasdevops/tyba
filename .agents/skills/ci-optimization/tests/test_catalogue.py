import glob
import os
import re
import unittest

ROOT = os.path.join(os.path.dirname(__file__), "..")
APPLIES = {"all", "github", "forgejo", "rust", "gradle", "containers", "release"}


def rules():
    for f in sorted(glob.glob(os.path.join(ROOT, "references", "*.md"))):
        if f.endswith("FORMAT.md"):
            continue
        with open(f, encoding="utf-8") as fh:
            for block in re.split(r"^### ", fh.read(), flags=re.M)[1:]:
                yield os.path.basename(f), block


class Catalogue(unittest.TestCase):
    def test_every_rule_has_the_format_fields_and_a_unique_id(self):
        seen = {}
        for f, block in rules():
            rid = block.split(":", 1)[0]
            self.assertRegex(rid, r"^[A-Z]+-\d{2}$", f)
            self.assertNotIn(rid, seen, f"{rid} in {f} and {seen.get(rid)}")
            seen[rid] = f
            applies = re.search(r"^- Applies: (.+)$", block, re.M)
            self.assertIsNotNone(applies, f"{rid} lacks Applies")
            self.assertLessEqual({a.strip() for a in applies.group(1).split(",")}, APPLIES, rid)
            self.assertRegex(block, r"(?m)^- Level: (must|should)$", rid)
            self.assertRegex(block, r"(?m)^- Source: https://\S+$", rid)

    def test_one_prefix_per_file(self):
        prefixes = {}
        for f, block in rules():
            prefixes.setdefault(f, set()).add(block.split("-", 1)[0])
        for f, p in prefixes.items():
            self.assertEqual(len(p), 1, f)

    def test_rule_references_point_at_rules(self):
        ids = {block.split(":", 1)[0] for _, block in rules()}
        for p in glob.glob(os.path.join(ROOT, "references", "*.md")) + [os.path.join(ROOT, "SKILL.md")]:
            with open(p, encoding="utf-8") as fh:
                text = fh.read()
            for ref in re.findall(r"\b([A-Z]{2,}-\d{2})\b", text):
                if ref.startswith(("PREFIX", "SHA")):
                    continue
                self.assertIn(ref, ids)

    def test_skill_md_names_every_reference_file(self):
        with open(os.path.join(ROOT, "SKILL.md"), encoding="utf-8") as fh:
            skill = fh.read()
        for f in glob.glob(os.path.join(ROOT, "references", "*.md")):
            name = os.path.basename(f)
            if name != "FORMAT.md":
                self.assertIn(f"references/{name}", skill)


if __name__ == "__main__":
    unittest.main()
