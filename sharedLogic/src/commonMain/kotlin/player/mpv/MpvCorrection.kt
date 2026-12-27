package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.Path

/**
 * The colour correction of the video by [port], which reads shaders only from files: they are written to [folder]. Runs on [io], which must
 * run one task at a time, so that the last matrix stays.
 */
public class MpvCorrection(private val port: MpvPort, private val folder: Path, private val io: CoroutineDispatcher) {
    private val files = systemFileSystem()

    /** Corrects the picture with [matrix] (see [correctionShader]), or with nothing when it is null. */
    public suspend fun use(matrix: FloatArray?): Unit = withContext(io) {
        // why: a phone without room cannot hold the shader, and an error would end the screen that shows the video
        val shader = matrix?.let { runCatchingExceptions { write(it) }.getOrNull() }
        port.command(if (shader == null) "change-list glsl-shaders clr \"\"" else "change-list glsl-shaders set ${quoted("$shader")}")
    }

    // why: mpv reads a file once and then goes by its name, so each matrix has its own, and it reads on its own time, so the file is whole from the start
    private fun write(matrix: FloatArray): Path {
        val shader = folder / "correction-${matrix.contentHashCode().toUInt().toString(16)}.glsl"
        val half = folder / "correction.part"
        files.write(half) { writeUtf8(correctionShader(matrix)) }
        files.atomicMove(half, shader)
        return shader
    }
}
