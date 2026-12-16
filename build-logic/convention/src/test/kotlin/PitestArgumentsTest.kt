import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertEquals

class PitestArgumentsTest {
    @TempDir
    lateinit var dir: Path

    private fun arguments(threshold: Int = 0, packages: List<String> = listOf("a.b.*")): Map<String, String> {
        val project = project(dir)
        val file = { name: String -> dir.resolve(name).toFile() }
        val args = PitestArguments(
            classpath = project.files(file("test-classes"), file("main-classes")),
            sources = project.files(file("commonMain"), file("jvmMain")),
            mutable = project.files(file("main-classes")),
            packages = project.provider { packages },
            tests = project.provider { "a.b.*Test" },
            threshold = project.provider { threshold },
            reportDir = project.provider { project.layout.projectDirectory.dir("reports/pitest") },
            tmpDir = project.provider { project.layout.projectDirectory.dir("tmp/pitest") },
        ).asArguments()
        // why: PIT takes its options as "--name value" pairs, so a list of an odd length or a value starting with -- would be a broken command line
        assertEquals(0, args.size % 2, args.toString())
        return args.chunked(2).associate { (name, value) -> name to value }
    }

    @Test
    fun passesTheClassesTheTestsAndThePathsInPitsOptions() {
        val args = arguments(threshold = 50, packages = listOf("a.b.library.*", "a.b.sync.*"))
        assertEquals("a.b.library.*,a.b.sync.*", args.getValue("--targetClasses"))
        assertEquals("a.b.*Test", args.getValue("--targetTests"))
        assertEquals("${dir.resolve("test-classes")},${dir.resolve("main-classes")}", args.getValue("--classPath"))
        assertEquals(dir.resolve("main-classes").toString(), args.getValue("--mutableCodePaths"))
        assertEquals("${dir.resolve("commonMain")},${dir.resolve("jvmMain")}", args.getValue("--sourceDirs"))
        assertEquals(dir.resolve("reports/pitest").toString(), args.getValue("--reportDir"))
        assertEquals("50", args.getValue("--mutationThreshold"))
    }

    @Test
    fun pointsPitsMinionsAtTheTemporaryDirectory() {
        assertEquals("-Xmx768m,-Djava.io.tmpdir=${dir.resolve("tmp/pitest")}", arguments().getValue("--jvmArgs"))
    }

    @Test
    fun skipsGeneratedClassesAndKeepsTheTimeoutShort() {
        val args = arguments()
        assertEquals("*_Impl,*_Impl\$*,*\$\$serializer", args.getValue("--excludedClasses"))
        assertEquals("2000", args.getValue("--timeoutConst"))
    }

    @Test
    fun writesHtmlAndXmlReportsWithoutATimestampedDirectory() {
        val args = arguments()
        assertEquals("HTML,XML", args.getValue("--outputFormats"))
        assertEquals("false", args.getValue("--timestampedReports"))
        assertEquals("2", args.getValue("--threads"))
    }

    @Test
    fun readsTheProvidersWhenTheArgumentsAreAskedFor() {
        var threshold = 10
        val project = project(dir)
        val provider = PitestArguments(
            classpath = project.files(),
            sources = project.files(),
            mutable = project.files(),
            packages = project.provider { listOf("p.*") },
            tests = project.provider { "t" },
            threshold = project.provider { threshold },
            reportDir = project.provider { project.layout.projectDirectory.dir("r") },
            tmpDir = project.provider { project.layout.projectDirectory.dir("t") },
        )
        threshold = 75
        assertEquals("75", provider.asArguments().chunked(2).associate { (n, v) -> n to v }.getValue("--mutationThreshold"))
    }
}
