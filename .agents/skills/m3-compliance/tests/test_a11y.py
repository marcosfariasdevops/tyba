import unittest

from helpers import project, run

import a11y


class A11yTest(unittest.TestCase):
    def out(self, files):
        return run(a11y, [project(files)])[1]

    def test_small_clickable_targets(self):
        out = self.out({
            "src/commonMain/kotlin/A.kt": "val m = Modifier.size(32.dp).clickable { }\nval ok = Modifier.size(32.dp).minimumInteractiveComponentSize().clickable { }\nval big = Modifier.size(48.dp).clickable { }\n",
            "src/desktopMain/kotlin/B.kt": "val m = Modifier\n    .size(width = 32.dp, height = 20.dp)\n    .clickable(onClick = f)\n",
        })
        self.assertIn("A.kt:1: A11Y-08", out)
        self.assertIn("B.kt:1: A11Y-11", out)
        self.assertEqual(out.count("A11Y-0"), 1)

    def test_desktop_target_threshold_is_24(self):
        self.assertEqual(self.out({"src/jvmMain/kotlin/B.kt": "val m = Modifier.size(28.dp).clickable { }\n"}), "")

    def test_literal_descriptions_min_size_focus_and_font_scale(self):
        out = self.out({"src/commonMain/kotlin/A.kt": """
            Icon(Icons.Default.Add, contentDescription = "Add")
            Icon(Icons.Default.Add, contentDescription = stringResource(Res.string.add))
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 32.dp) {}
            val m = Modifier.focusable().clickable { }
            val s = 12.dp.toSp()
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {}
        """})
        for rule in ("A11Y-13", "A11Y-10", "A11Y-24", "A11Y-29", "A11Y-31"):
            self.assertEqual(out.count(rule), 1, rule)


if __name__ == "__main__":
    unittest.main()
