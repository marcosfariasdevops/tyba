import unittest

from helpers import project, run

import contrast


class ContrastTest(unittest.TestCase):
    def test_ratio_matches_wcag_reference_values(self):
        self.assertAlmostEqual(contrast.ratio((0, 0, 0), (255, 255, 255)), 21.0, places=2)
        self.assertAlmostEqual(contrast.ratio((0x77,) * 3, (255,) * 3), 4.48, places=2)

    def test_failing_pair_is_reported_with_both_roles(self):
        root = project({"app/src/commonMain/kotlin/ui/theme/Theme.kt": """
            val Purple = Color(0xFF6750A4)
            val Lilac = Color(0xFFB69DF8)
            private val Light = lightColorScheme(
                primary = Purple,
                onPrimary = Lilac, // too close
            )
        """})
        code, out = run(contrast, [root])
        self.assertEqual(code, 1)
        self.assertIn("onPrimary on primary", out)
        self.assertIn("Theme.kt:4:", out)

    def test_passing_scheme_and_values_from_another_file(self):
        root = project({
            "src/commonMain/kotlin/theme/Color.kt": "val Ink = Color(0xFF000000)\nval Paper = Color(0xFFFFFFFF)\n",
            "src/commonMain/kotlin/theme/Theme.kt": "val s = darkColorScheme(surface = Paper, onSurface = Ink, outline = Color(0xFF767676))\n",
        })
        self.assertEqual(run(contrast, [root]), (0, ""))

    def test_dynamic_schemes_and_tests_are_skipped(self):
        root = project({
            "src/androidMain/kotlin/T.kt": "val s = dynamicLightColorScheme(context)\n",
            "src/commonTest/kotlin/T.kt": "val s = lightColorScheme(primary = Color(0xFFFFFFFF), onPrimary = Color(0xFFFFFFFF))\n",
        })
        self.assertEqual(run(contrast, [root])[0], 0)

    def test_pairs_come_from_the_catalogue(self):
        pairs = {(f, b): m for f, b, m in contrast.PAIRS}
        self.assertEqual(pairs[("onPrimary", "primary")], 4.5)
        self.assertEqual(pairs[("outline", "surface")], 3.0)
        self.assertIn(("onPrimaryFixed", "primaryFixed"), pairs)

    def test_pair_mode(self):
        self.assertEqual(run(contrast, ["--pair", "#FFFFFF", "6750A4"])[0], 0)
        self.assertEqual(run(contrast, ["--pair", "777777", "FFFFFF"])[0], 1)
        self.assertEqual(run(contrast, ["--pair", "777777", "FFFFFF", "3"])[0], 0)


if __name__ == "__main__":
    unittest.main()
