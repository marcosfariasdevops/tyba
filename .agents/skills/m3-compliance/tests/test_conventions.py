import unittest

from helpers import project, run

import conventions

UI = "src/commonMain/kotlin/ui/Screen.kt"


class ConventionsTest(unittest.TestCase):
    def findings(self, files):
        return run(conventions, [project(files)])[1]

    def ui(self, body, path=UI, package="ui"):
        return self.findings({path: f"package {package}\n\n{body}\n"})

    def test_name_01_unit_composable_must_be_pascal_case(self):
        self.assertIn("NAME-01", self.ui("@Composable fun profileCard(modifier: Modifier = Modifier) { Text(\"a\") }"))
        out = self.ui("@Composable fun ProfileCard(modifier: Modifier = Modifier) { Text(\"a\") }\n"
                      "@Composable fun rememberThing() { }")
        self.assertNotIn("NAME-01", out)

    def test_name_03_value_composable_must_be_camel_case(self):
        self.assertIn("NAME-03", self.ui("@Composable fun Count(): Int { return 1 }"))
        self.assertNotIn("NAME-03", self.ui("@Composable fun count(): Int { return 1 }"))
        self.assertNotIn("NAME-03", self.ui("@Composable fun Box(modifier: Modifier = Modifier): Unit { }"))

    def test_name_04_remembering_factory_needs_prefix(self):
        bad = "@Composable fun appState(): AppState { return remember { AppState() } }"
        self.assertIn("NAME-04", self.ui(bad))
        ok = "@Composable fun rememberAppState(): AppState { return remember { AppState() } }"
        self.assertNotIn("NAME-04", self.ui(ok))
        self.assertNotIn("NAME-04", self.ui("@Composable fun size(): Int { return LocalX.current }"))

    def test_api_02_public_unit_composable_needs_modifier(self):
        self.assertIn("API-02", self.ui("@Composable fun Card(title: String) { }"))
        ok = ("@Composable fun Card(modifier: Modifier = Modifier) { }\n"
              "@Composable private fun Inner() { }\n"
              "@Composable internal fun Inner2() { }\n"
              "@Preview @Composable fun CardPreview() { }")
        self.assertNotIn("API-02", self.ui(ok))

    def test_api_02_multiline_preview_annotation_is_exempt(self):
        out = self.ui("@Preview(\n  name = \"x\",\n)\n@Composable\nfun CardPreview() { }")
        self.assertNotIn("API-02", out)

    def test_api_03_modifier_parameter_must_be_named_modifier(self):
        self.assertIn("API-03", self.ui("@Composable fun Card(mod: Modifier = Modifier) { }"))
        self.assertNotIn("API-03", self.ui("@Composable fun Card(modifier: Modifier = Modifier) { }"))

    def test_api_04_modifier_must_default_to_modifier(self):
        self.assertIn("API-04", self.ui("@Composable fun Card(modifier: Modifier) { }"))
        self.assertIn("API-04", self.ui("@Composable fun Card(modifier: Modifier? = null) { }"))
        self.assertIn("API-04", self.ui("@Composable fun Card(modifier: Modifier = Modifier.fillMaxWidth()) { }"))
        self.assertNotIn("API-04", self.ui("@Composable fun Card(modifier: Modifier = Modifier) { }"))
        self.assertNotIn("API-04", self.ui("@Composable private fun Row(modifier: Modifier) { }"))
        self.assertIn("API-04", self.ui("@Composable internal fun Row(modifier: Modifier) { }"))
        inherited = self.ui("class A { @Composable override fun Surface(modifier: Modifier) { } }")
        self.assertNotIn("API-04", inherited)

    def test_api_04_skips_declarations_without_a_body(self):
        out = self.ui("interface Host {\n    @Composable fun DragArea(modifier: Modifier, content: @Composable () -> Unit)\n}\n"
                      "expect class P { @Composable fun Pane(modifier: Modifier) }\n"
                      "abstract class S { @Composable abstract fun Slot(modifier: Modifier) }")
        self.assertNotIn("API-04", out)
        self.assertNotIn("API-02", out)
        self.assertIn("API-04", self.ui("@Composable fun Card(modifier: Modifier) { }"))

    def test_name_04_skips_state_readers(self):
        for body in (
            "@Composable fun autoload(list: L): Boolean { val lib = LocalLib.current; return remember(lib) { lib.a(list) }.collectAsState(true).value }",
            "@Composable fun systemTheme(): SystemTheme { val ctx = LocalContext.current; return remember(ctx) { SystemTheme(ctx) } }",
            "@Composable fun dark(): Boolean { val d = isSystemInDarkTheme(); return remember(d) { !d } }",
            "@Composable fun count(): Int = remember { flow }.collectAsState(0).value",
            "@Composable fun reduced(): Boolean { var r by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { r = read() }; return r }",
            "@Composable fun changes(s: String): Int { var n by remember(s) { mutableIntStateOf(0) }; return n }",
            "@Composable fun label(n: Int): String { val s = remember(n) { n * 2 }; return stringResource(R.x, s) }",
        ):
            self.assertNotIn("NAME-04", self.ui(body), body)
        self.assertIn("NAME-04", self.ui("@Composable fun appState(): AppState { return remember { AppState() } }"))

    def test_api_05_single_modifier_parameter(self):
        bad = "@Composable fun Card(modifier: Modifier = Modifier, contentModifier: Modifier = Modifier) { }"
        self.assertIn("API-05", self.ui(bad))
        self.assertNotIn("API-05", self.ui("@Composable fun Card(modifier: Modifier = Modifier, onClick: () -> Modifier) { }"))

    def test_api_07_received_modifier_must_start_the_chain(self):
        bad = ("@Composable fun Card(modifier: Modifier = Modifier) {\n"
               "    Box(Modifier\n        .padding(8.dp)\n        .then(modifier))\n}")
        out = self.ui(bad)
        self.assertIn("API-07", out)
        self.assertIn(":4:", out)
        ok = ("@Composable fun Card(modifier: Modifier = Modifier) {\n"
              "    Box(modifier.padding(8.dp))\n    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center)\n}")
        self.assertNotIn("API-07", self.ui(ok))

    def test_preview_02_name_ends_in_preview(self):
        self.assertIn("PREVIEW-02", self.ui("@Preview\n@Composable\nfun CardLight() { }"))
        self.assertNotIn("PREVIEW-02", self.ui("@Preview\n@Composable\nfun CardPreview() { }"))

    def test_struct_06_package_matches_directory(self):
        path = "src/commonMain/kotlin/com/acme/ui/Screen.kt"
        self.assertIn("STRUCT-06", self.findings({path: "package com.acme.data\n"}))
        for package in ("com.acme.ui", "acme.ui", "org.base.com.acme.ui"):
            self.assertNotIn("STRUCT-06", self.findings({path: f"package {package}\n"}), package)
        self.assertNotIn("STRUCT-06", self.findings({"src/commonMain/kotlin/Main.kt": "fun main() {}\n"}))

    def test_struct_02_common_main_has_no_platform_imports(self):
        for imp in ("android.os.Build", "androidx.activity.compose.setContent", "java.awt.Desktop", "javax.swing.JFrame", "platform.UIKit.UIView"):
            self.assertIn("STRUCT-02", self.ui(f"import {imp}\n"), imp)
        ok = self.ui("import androidx.compose.runtime.Composable\nimport java.util.UUID\n")
        self.assertNotIn("STRUCT-02", ok)
        android = self.ui("import android.os.Build\n", path="src/androidMain/kotlin/ui/Screen.kt")
        self.assertNotIn("STRUCT-02", android)

    def test_state_05_mutable_state_needs_remember(self):
        bad = "@Composable fun Card(modifier: Modifier = Modifier) {\n    val s = mutableStateOf(0)\n}"
        out = self.ui(bad)
        self.assertIn("STATE-05", out)
        ok = ("@Composable fun Card(modifier: Modifier = Modifier) {\n"
              "    var a by remember { mutableStateOf(0) }\n"
              "    val b = remember(key) { mutableStateListOf<Int>() }\n"
              "    val c = rememberSaveable(stateSaver = S) { mutableStateOf(1) }\n"
              "}\nclass Holder { val x = mutableStateOf(0) }")
        self.assertNotIn("STATE-05", self.ui(ok))

    def test_state_07_android_main_uses_lifecycle_collection(self):
        android = "src/androidMain/kotlin/ui/Screen.kt"
        self.assertIn("STATE-07", self.ui("val a = flow.collectAsState()", path=android))
        self.assertNotIn("STATE-07", self.ui("val a = flow.collectAsStateWithLifecycle()", path=android))
        self.assertNotIn("STATE-07", self.ui("val a = flow.collectAsState()"))

    def test_state_08_common_main_uses_lifecycle_collection(self):
        self.assertIn("STATE-08", self.ui("val a = flow.collectAsState()"))
        self.assertNotIn("STATE-08", self.ui("val a = flow.collectAsStateWithLifecycle()"))
        self.assertNotIn("STATE-08", self.ui("val a = flow.collectAsState()", path="src/androidMain/kotlin/ui/Screen.kt"))

    def test_comments_strings_and_tests_are_ignored(self):
        out = self.findings({
            UI: 'package ui\n// @Composable fun bad() { }\nval s = "@Composable fun bad() { }"\n',
            "src/commonTest/kotlin/ui/T.kt": "package wrong\n@Composable fun bad() { }\n",
        })
        self.assertEqual(out, "")

    def test_exit_code(self):
        code, _ = run(conventions, [project({UI: "package ui\n@Composable fun bad() { }\n"})])
        self.assertEqual(code, 1)


if __name__ == "__main__":
    unittest.main()
