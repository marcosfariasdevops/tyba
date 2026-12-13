import org.gradle.api.GradleException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CoverageRatchetTest {
    @TempDir
    lateinit var dir: Path

    /** One package element of a JaCoCo-format report; [lines] and [branches] are covered/missed pairs, a null pair writes no counter. */
    private fun pkg(name: String, lines: Pair<Int, Int>?, branches: Pair<Int, Int>?): String {
        fun counter(type: String, c: Pair<Int, Int>?) = c?.let { "<counter type=\"$type\" missed=\"${it.second}\" covered=\"${it.first}\"/>" }.orEmpty()
        return "<package name=\"$name\">${counter("LINE", lines)}${counter("BRANCH", branches)}</package>"
    }

    private fun verify(packages: List<String>, floors: String, modules: List<String>) {
        val report = dir.resolve("report.xml")
        // why: the real Kover report declares the JaCoCo DTD, which is not on disk; the task must not try to load it
        report.writeText(
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE report PUBLIC \"-//JACOCO//DTD Report 1.1//EN\" \"report.dtd\"><report name=\"r\">${packages.joinToString("")}</report>",
        )
        val floorsFile = dir.resolve("floors.properties").apply { writeText(floors) }
        val task = project(dir).tasks.register("ratchet", CoverageRatchet::class.java).get()
        task.report.set(report.toFile())
        task.floors.set(floorsFile.toFile())
        task.modules.set(modules)
        task.verify()
    }

    private val floors = "app.package=a/app\napp.line=80\napp.branch=70\n"

    private fun failure(packages: List<String>, floors: String = this.floors, modules: List<String> = listOf("app")): String = assertFailsWith<GradleException> { verify(packages, floors, modules) }.message.orEmpty()

    @Test
    fun passesWhenCoverageMeetsTheFloors() = verify(listOf(pkg("a/app", 80 to 20, 70 to 30)), floors, listOf("app"))

    @Test
    fun sumsEveryPackageUnderTheModulePrefix() = verify(listOf(pkg("a/app", 50 to 50, 70 to 30), pkg("a/app/sub", 110 to 0, null)), floors, listOf("app"))

    @Test
    fun ignoresAPackageThatOnlySharesTheNamePrefix() {
        val message = failure(listOf(pkg("a/app", 50 to 50, 70 to 30), pkg("a/application", 1000 to 0, null)))
        assertTrue("app line coverage 50.00% is below its floor of 80.0%" in message, message)
    }

    @Test
    fun failsBelowTheLineFloor() {
        val message = failure(listOf(pkg("a/app", 79 to 21, 70 to 30)))
        assertTrue("app line coverage 79.00% is below its floor of 80.0%" in message, message)
    }

    @Test
    fun failsBelowTheBranchFloor() {
        val message = failure(listOf(pkg("a/app", 80 to 20, 69 to 31)))
        assertTrue("app branch coverage 69.00% is below its floor of 70.0%" in message, message)
    }

    @Test
    fun aModuleWithoutBranchesCountsAsFullyCovered() = verify(listOf(pkg("a/app", 80 to 20, null)), floors, listOf("app"))

    @Test
    fun noLinesUnderThePackageFails() {
        val message = failure(listOf(pkg("a/app", 0 to 0, null)))
        assertTrue("app has no lines under a/app in the report" in message, message)
    }

    @Test
    fun noClassesUnderThePackageFails() {
        val message = failure(listOf(pkg("a/other", 10 to 0, null)))
        assertTrue("app: no classes under a/app in the report: renamed or excluded?" in message, message)
    }

    @Test
    fun aMeasuredModuleWithoutFloorsFails() {
        val message = failure(listOf(pkg("a/app", 80 to 20, 70 to 30)), "app.package=a/app\napp.line=80\n")
        assertTrue("app has no app.branch in config/coverage/floors.properties" in message, message)
    }

    @Test
    fun floorsForAModuleThatIsNotMeasuredFail() {
        val message = failure(listOf(pkg("a/app", 80 to 20, 70 to 30)), floors + "gone.package=a/gone\n")
        assertTrue("gone has floors but is not a measured module" in message, message)
    }

    @Test
    fun reportsEveryFailureTogether() {
        val message = failure(
            listOf(pkg("a/app", 10 to 90, 10 to 90)),
        )
        assertTrue("app line coverage" in message && "app branch coverage" in message, message)
    }
}
