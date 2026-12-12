import glob
import os
import re
import unittest

import helpers  # noqa: F401  (puts scripts/ on sys.path)

import check

ROOT = os.path.join(os.path.dirname(__file__), "..")


def read(path):
    with open(path, encoding="utf-8") as fh:
        return fh.read()


class CatalogueTest(unittest.TestCase):
    def rules(self):
        for f in sorted(glob.glob(os.path.join(ROOT, "references", "*.md"))):
            if f.endswith("FORMAT.md"):
                continue
            with open(f, encoding="utf-8") as fh:
                for block in re.split(r"^### ", fh.read(), flags=re.M)[1:]:
                    yield os.path.basename(f), block

    def test_every_rule_has_the_format_fields_and_a_unique_id(self):
        seen = {}
        for f, block in self.rules():
            rid = block.split(":", 1)[0]
            self.assertRegex(rid, r"^[A-Z0-9]+-\d{2,}$", f)
            self.assertNotIn(rid, seen, f"{rid} in {f} and {seen.get(rid)}")
            seen[rid] = f
            for field in ("- Scope:", "- Level:", "- Check:", "- Source: http"):
                self.assertIn(field, block, f"{rid} ({f}) lacks {field}")

    def test_every_rule_a_script_emits_is_in_the_catalogue(self):
        known = set(check.catalogue())
        emitted = set()
        for p in glob.glob(os.path.join(ROOT, "scripts", "*.py")):
            with open(p, encoding="utf-8") as fh:
                emitted |= set(re.findall(r'"([A-Z0-9]+-\d{2})"', fh.read()))
        self.assertEqual(emitted - known, set())

    def test_script_rules_name_an_existing_script(self):
        for f, block in self.rules():
            m = re.search(r"- Check: `script` \(([^)]*)\)", block)
            if m:
                for name in m.group(1).split(", "):
                    self.assertTrue(os.path.exists(os.path.join(ROOT, "scripts", name)), f"{block[:12]} names {name}")

    def test_skill_md_lists_the_scripted_rules_per_file(self):
        with open(os.path.join(ROOT, "SKILL.md"), encoding="utf-8") as fh:
            skill = fh.read()
        for row in check.coverage():
            self.assertIn(row, skill, "run `python3 scripts/check.py --coverage` and paste the table into SKILL.md")

    def test_coverage_flag_prints_the_table(self):
        code, out = helpers.run(check, ["--coverage"])
        self.assertEqual(code, 0)
        self.assertEqual(out.splitlines(), check.coverage())

    def test_every_rule_a_script_emits_is_marked_script_with_that_script(self):
        rules = check.catalogue()
        for p in glob.glob(os.path.join(ROOT, "scripts", "*.py")):
            with open(p, encoding="utf-8") as fh:
                for rid in set(re.findall(r'"([A-Z0-9]+-\d{2})"', fh.read())):
                    self.assertEqual(rules[rid]["check"], "script", f"{rid} is emitted by {os.path.basename(p)}")
        for f, block in self.rules():
            m = re.search(r"- Check: `script` \(([^)]*)\)", block)
            if m:
                rid = block.split(":", 1)[0]
                emitters = [n for n in m.group(1).split(", ") if f'"{rid}"' in read(os.path.join(ROOT, "scripts", n))]
                self.assertTrue(emitters, f"{rid} names {m.group(1)}, which never emits it")

    def test_rule_ids_cited_in_needs_md_exist(self):
        known = set(check.catalogue())
        cited = set(re.findall(r"`([A-Z0-9]+-\d{2})`", read(os.path.join(ROOT, "references", "needs.md"))))
        self.assertEqual(cited - known, set())

    def test_a_rule_a_script_emits_is_marked_script(self):
        rules = check.catalogue()
        for rid in ("ID-01", "MAN-04", "MOD-01", "SOCK-05", "FS-02", "DBUS-01", "DESK-01", "META-01"):
            self.assertEqual(rules[rid]["check"], "script", rid)


if __name__ == "__main__":
    unittest.main()
