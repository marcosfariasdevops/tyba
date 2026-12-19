package io.gitlab.marcosfariasdev.tyba.architecture

/**
 * Architecture-test source helpers. Kotlin comments and string literals are blanked while keeping line breaks and
 * `${...}` template expressions, so rules see executable code without scanning literal error text.
 */
internal fun blankCommentsAndStrings(text: String): String = BlankScanner(text).run()

private class BlankScanner(private val text: String) {
    private val n = text.length
    private val out = StringBuilder(n)
    private var i = 0

    fun run(): String {
        code(untilBrace = false)
        return out.toString()
    }

    private fun blank(c: Char) {
        out.append(if (c == '\n') '\n' else ' ')
    }

    private fun code(untilBrace: Boolean) {
        var braces = 0
        while (i < n) {
            val c = text[i]
            when {
                c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    while (i < n && text[i] != '\n') {
                        blank(text[i])
                        i++
                    }
                }

                c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    var depth = 1
                    blank('/')
                    blank('*')
                    i += 2
                    while (i < n && depth > 0) {
                        if (text[i] == '/' && i + 1 < n && text[i + 1] == '*') {
                            depth++
                            blank('/')
                            blank('*')
                            i += 2
                        } else if (text[i] == '*' && i + 1 < n && text[i + 1] == '/') {
                            depth--
                            blank('*')
                            blank('/')
                            i += 2
                        } else {
                            blank(text[i])
                            i++
                        }
                    }
                }

                c == '"' && i + 2 < n && text[i + 1] == '"' && text[i + 2] == '"' -> rawString()

                c == '"' -> string()

                c == '\'' -> charLiteral()

                untilBrace && c == '{' -> {
                    braces++
                    out.append(c)
                    i++
                }

                untilBrace && c == '}' -> {
                    if (braces == 0) {
                        out.append(c)
                        i++
                        return
                    }
                    braces--
                    out.append(c)
                    i++
                }

                else -> {
                    out.append(c)
                    i++
                }
            }
        }
    }

    private fun template(): Boolean {
        if (i + 1 < n && text[i] == '$' && text[i + 1] == '{') {
            blank('$')
            out.append('{')
            i += 2
            code(untilBrace = true)
            return true
        }
        return false
    }

    private fun string() {
        blank('"')
        i++
        while (i < n) {
            val c = text[i]
            when {
                c == '\\' -> {
                    blank(c)
                    i++
                    if (i < n) {
                        blank(text[i])
                        i++
                    }
                }

                c == '"' -> {
                    blank(c)
                    i++
                    return
                }

                c == '$' && template() -> Unit

                else -> {
                    blank(c)
                    i++
                }
            }
        }
    }

    private fun rawString() {
        repeat(3) { blank('"') }
        i += 3
        while (i < n) {
            if (i + 2 < n && text[i] == '"' && text[i + 1] == '"' && text[i + 2] == '"') {
                repeat(3) { blank('"') }
                i += 3
                return
            }
            val c = text[i]
            if (c == '$' && template()) continue
            blank(c)
            i++
        }
    }

    private fun charLiteral() {
        blank('\'')
        i++
        while (i < n) {
            val c = text[i]
            if (c == '\\') {
                blank(c)
                i++
                if (i < n) {
                    blank(text[i])
                    i++
                }
            } else if (c == '\'') {
                blank(c)
                i++
                return
            } else {
                blank(c)
                i++
            }
        }
    }
}

private val importPattern = Regex("""(?m)^[ \t]*import[ \t]+([A-Za-z_][\w.]*\*?)(?:[ \t]+as[ \t]+([A-Za-z_]\w*))?""")

private fun lineAt(text: String, index: Int): Int = 1 + text.substring(0, index.coerceAtMost(text.length)).count { it == '\n' }

private fun snippet(match: MatchResult): String = match.value.replace(Regex("\\s+"), " ").trim().take(80)

/**
 * Kotlin collection calls that resolve only on the JVM: sortedMapOf, toSortedMap and Java Map.putIfAbsent.
 * Detection is a source convention: comments and literals are ignored, explicit import aliases are resolved, and a
 * function or property with the same name declared in the file exempts that name there. A same-named member on an
 * unrelated type declared in another file is not distinguished without a compiler.
 */
internal fun jvmCollectionCallViolations(path: String, text: String): List<String> {
    val code = blankCommentsAndStrings(text)
    val importedSortedMap = mutableSetOf("sortedMapOf")
    val importedToSorted = mutableSetOf("toSortedMap")
    for (m in importPattern.findAll(code)) {
        val name = m.groupValues[1]
        val local = m.groupValues[2].ifEmpty { name.substringAfterLast('.') }
        when (name) {
            "kotlin.collections.sortedMapOf" -> importedSortedMap += local
            "kotlin.collections.toSortedMap" -> importedToSorted += local
        }
    }
    val declarations = mutableSetOf<String>()
    for (m in Regex("""\bfun\s+(?:<[^>\n]*>\s*)?(?:[\w.]+\.)?(sortedMapOf|toSortedMap|putIfAbsent)\s*\(""").findAll(code)) {
        declarations += m.groupValues[1]
    }
    for (m in Regex("""\b(?:val|var)\s+(sortedMapOf|toSortedMap|putIfAbsent)\b""").findAll(code)) {
        declarations += m.groupValues[1]
    }
    val violations = mutableListOf<String>()
    fun report(match: MatchResult, label: String) {
        val index = match.range.first + match.value.indexOfFirst { it.isLetter() }.coerceAtLeast(0)
        violations += "$path:${lineAt(code, index)}: $label (${snippet(match)})"
    }
    val sortedNames = importedSortedMap - declarations
    if (sortedNames.isNotEmpty()) {
        val calls = Regex("""(?<![\w.])(?:${sortedNames.joinToString("|") { Regex.escape(it) }})\s*(?:<[^<>()]*>\s*)?\(""")
        calls.findAll(code).forEach { report(it, "JVM sortedMapOf call") }
    }
    val toSortedNames = importedToSorted - declarations
    if (toSortedNames.isNotEmpty()) {
        val calls = Regex("""\.\s*(?:${toSortedNames.joinToString("|") { Regex.escape(it) }})\s*(?:<[^<>()]*>\s*)?\(""")
        calls.findAll(code).forEach { report(it, "JVM toSortedMap call") }
    }
    if ("putIfAbsent" !in declarations) {
        val calls = Regex("""\.\s*putIfAbsent\s*(?:<[^<>()]*>\s*)?\(""")
        calls.findAll(code).forEach { report(it, "JVM Map.putIfAbsent call") }
    }
    Regex("""\bkotlin\s*\.\s*collections\s*\.\s*(sortedMapOf|toSortedMap)\s*(?:<[^<>()]*>\s*)?\(""").findAll(code)
        .forEach { report(it, "fully qualified JVM ${it.groupValues[1]} call") }
    return violations.sortedBy { Regex(""":(\d+):""").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
}

/**
 * Java/JDK imports and executable fully qualified references in a commonTest source file. Other source sets, and
 * comments and string literals (including literal stack traces), are left out.
 */
internal fun commonTestJdkViolations(path: String, text: String): List<String> {
    val normalized = path.replace('\\', '/')
    if (!Regex("""(?:^|/)src/commonTest/""").containsMatchIn(normalized)) return emptyList()
    val code = blankCommentsAndStrings(text)
    val violations = mutableListOf<String>()
    for (m in importPattern.findAll(code)) {
        val name = m.groupValues[1]
        if (name == "java" || name.startsWith("java.") || name == "javax" || name.startsWith("javax.")) {
            val index = m.range.first + m.value.indexOfFirst { it.isLetter() }
            violations += "$normalized:${lineAt(code, index)}: JDK import ${snippet(m)}"
        }
    }
    val body = Regex("""(?m)^[ \t]*import[ \t]+[^\n]*""").replace(code) { m -> m.value.map { if (it == '\n') it else ' ' }.joinToString("") }
    val reference = Regex("""(?<![\w.$])(?:java|javax)\.[A-Za-z_][\w]*(?:\.[A-Za-z_][\w]*)*""")
    for (m in reference.findAll(body)) {
        violations += "$normalized:${lineAt(body, m.range.first)}: JDK reference ${m.value}"
    }
    return violations.sortedBy { Regex(""":(\d+):""").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
}
