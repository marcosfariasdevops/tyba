package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

/** The library in the file [name], for the apps whose backup goes through the mapping step; null for any other file. */
internal fun readWorksBackup(name: String, bytes: ByteArray): WorksBackup? = when {
    isMihonBackup(name) || looksLikeMihonBackup(bytes) -> decodeMihonBackup(bytes).toWorks()
    else -> ImportFile(bytes, name = name).use { file -> if (looksLikeKotatsu(file)) readKotatsu(file) else null }
}
