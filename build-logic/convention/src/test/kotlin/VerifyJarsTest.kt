import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.lang.classfile.ClassFile
import java.lang.constant.ClassDesc
import java.lang.constant.ConstantDescs
import java.lang.constant.MethodTypeDesc
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class VerifyJarsTest {
    @TempDir
    lateinit var dir: Path

    // why: a method with a branch needs a stack map, so a class written without one is what the verifier refuses
    private fun branching(name: String, maps: ClassFile.StackMapsOption): ByteArray = ClassFile.of(maps).build(ClassDesc.of(name)) { type ->
        type.withMethodBody("pick", MethodTypeDesc.of(ConstantDescs.CD_int, ConstantDescs.CD_int), ClassFile.ACC_STATIC) { code ->
            val other = code.newLabel()
            code.iload(0).ifeq(other).iconst_1().ireturn().labelBinding(other).iconst_2().ireturn()
        }
    }

    private fun verify(vararg classes: Pair<String, ByteArray>) {
        ZipOutputStream(dir.resolve("jars").createDirectories().resolve("a.jar").toFile().outputStream()).use { zip ->
            classes.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry("$name.class"))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        val project = project(dir)
        val program = project.layout.file(project.provider { repositoryRoot().resolve("scripts/package/VerifyJars.java") })
        VerifyJars(project.provider { project.layout.projectDirectory.dir("jars") }, program, "app/").execute(project.tasks.register("proguard").get())
    }

    @Test
    fun takesClassesThatVerify() = verify("Good" to branching("Good", ClassFile.StackMapsOption.GENERATE_STACK_MAPS))

    @Test
    fun namesTheClassTheVerifierRefuses() {
        val failure = assertFailsWith<IllegalStateException> {
            verify("Good" to branching("Good", ClassFile.StackMapsOption.GENERATE_STACK_MAPS), "Bad" to branching("Bad", ClassFile.StackMapsOption.DROP_STACK_MAPS))
        }
        assertContains(failure.message.orEmpty(), "Bad.class in a.jar")
        assertContains(failure.message.orEmpty(), "2 classes, 1 refused")
    }
}
