import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
from plan import plan  # noqa: E402


def u(id, size, files, after=()):
    return {"id": id, "size": size, "files": list(files), "after": list(after)}


class PlanTest(unittest.TestCase):
    def test_disjoint_units_share_one_wave(self):
        p = plan([u("1", "m", ["a/x.kt"]), u("2", "m", ["b/y.kt"])])
        self.assertEqual(p["waves"], [[["1"], ["2"]]])

    def test_units_sharing_a_file_go_to_separate_waves(self):
        p = plan([u("1", "l", ["ui/Reader.kt", "ui/A.kt"]), u("2", "m", ["ui/Reader.kt"])])
        self.assertEqual(p["waves"], [[["1"]], [["2"]]])
        self.assertIn("ui/Reader.kt", p["notes"][0])

    def test_shared_ok_files_do_not_split_waves(self):
        p = plan([u("1", "m", ["ui/R.kt"]), u("2", "m", ["ui/R.kt"])], shared_ok=["ui/R.kt"])
        self.assertEqual(len(p["waves"]), 1)

    def test_small_units_on_one_module_are_grouped(self):
        p = plan([u("1", "s", ["ui/A.kt"]), u("2", "s", ["ui/B.kt"]), u("3", "s", ["core/C.kt"])])
        self.assertEqual(p["groups"], [["1", "2"]])
        self.assertEqual(sorted(map(tuple, p["waves"][0])), [("1", "2"), ("3",)])

    def test_no_group_keeps_one_unit_per_pull_request(self):
        p = plan([u("1", "s", ["ui/A.kt"]), u("2", "s", ["ui/B.kt"])], group=False)
        self.assertEqual(p["groups"], [])

    def test_max_group_caps_a_group(self):
        p = plan([u(str(i), "s", [f"ui/{i}.kt"]) for i in range(5)], max_group=2)
        self.assertEqual([len(g) for g in p["groups"]], [2, 2])

    def test_max_parallel_caps_a_wave(self):
        p = plan([u(str(i), "m", [f"m{i}/x.kt"]) for i in range(4)], max_parallel=3)
        self.assertEqual([len(w) for w in p["waves"]], [3, 1])

    def test_after_puts_a_unit_in_a_later_wave(self):
        p = plan([u("2", "m", ["b/y.kt"], after=["1"]), u("1", "m", ["a/x.kt"])])
        self.assertEqual(p["waves"], [[["1"]], [["2"]]])

    def test_larger_units_are_placed_first(self):
        p = plan([u("small", "m", ["ui/R.kt"]), u("big", "l", ["ui/R.kt"])])
        self.assertEqual(p["waves"][0], [["big"]])

    def test_module_depth_names_modules(self):
        p = plan([u("1", "s", ["app/src/A.kt"]), u("2", "s", ["app/test/B.kt"])], depth=2)
        self.assertEqual(p["groups"], [])

    def test_bad_input_is_refused(self):
        with self.assertRaises(ValueError):
            plan([u("1", "xl", [])])
        with self.assertRaises(ValueError):
            plan([u("1", "m", [], after=["9"])])
        with self.assertRaises(ValueError):
            plan([u("1", "m", ["a"], after=["2"]), u("2", "m", ["b"], after=["1"])])


if __name__ == "__main__":
    unittest.main()
