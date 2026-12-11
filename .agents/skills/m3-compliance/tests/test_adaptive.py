import unittest

from helpers import project, run

import adaptive

UI = "src/commonMain/kotlin/ui/App.kt"


class AdaptiveTest(unittest.TestCase):
    def out(self, files):
        return run(adaptive, [project(files)])[1]

    def test_hand_written_breakpoints_and_device_checks(self):
        out = self.out({UI: """
            @Composable fun App() = BoxWithConstraints {
                if (maxWidth >= 840.dp) Two() else One()
                val w = LocalConfiguration.current.screenWidthDp
                val c = calculateWindowSizeClass(activity)
                if (device.isTablet) Wide()
                if (width <= 0.dp) return
            }
        """})
        self.assertEqual(out.count("LAYOUT-01"), 2)
        self.assertIn("LAYOUT-02", out)
        self.assertIn("LAYOUT-06", out)

    def test_window_size_class_passes(self):
        self.assertEqual(self.out({UI: """
            @Composable fun App() {
                val c = currentWindowAdaptiveInfo().windowSizeClass
                if (c.isWidthAtLeastBreakpoint(WIDTH_DP_EXPANDED_LOWER_BOUND)) Two() else One()
            }
        """}), "")

    def test_navigation_counts_and_hand_switching(self):
        out = self.out({UI: """
            @Composable fun Nav(rail: Boolean) {
                if (rail) NavigationRail { NavigationRailItem(a); NavigationRailItem(b) }
                else NavigationBar { NavigationBarItem(a); NavigationBarItem(b); NavigationBarItem(c); NavigationBarItem(d); NavigationBarItem(e); NavigationBarItem(f) }
            }
        """})
        self.assertIn("NAV-05", out)
        self.assertIn("NAV-02", out)

    def test_looped_items_are_not_counted_and_suite_scaffold_passes(self):
        self.assertEqual(self.out({UI: """
            @Composable fun Nav() {
                NavigationSuiteScaffold(navigationSuiteItems = { })
                NavigationBar { dests.forEach { NavigationBarItem(it) } }
                NavigationRail { dests.forEach { NavigationRailItem(it) } }
            }
        """}), "")


if __name__ == "__main__":
    unittest.main()
