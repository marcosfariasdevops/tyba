package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** An auto-backup folder in memory, for tests. */
public class MemoryBackupFolder(
    public val files: MutableMap<String, ByteArray> = linkedMapOf(),
    public var failWrite: Boolean = false,
    public var failList: Boolean = false,
    public var failDelete: Boolean = false,
) : AutoBackupFolder {
    override suspend fun write(name: String, bytes: ByteArray) {
        check(!failWrite) { "write failed" }
        files[name] = bytes
    }
    override suspend fun list(): List<String> {
        check(!failList) { "list failed" }
        return files.keys.toList()
    }
    override suspend fun delete(name: String) {
        check(!failDelete) { "delete failed" }
        files.remove(name)
    }
}
