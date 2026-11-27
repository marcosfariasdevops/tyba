package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A folder and the playlists tagged with it (ADR 0023). */
public data class FolderSummary(val folder: PlaylistFolder, val playlistIds: Set<Long>)

/** Oldest first. */
public fun Library.playlistFolders(): Flow<List<FolderSummary>> =
    combine(db.playlists().observeFolders(), db.playlists().observeFolderMembers()) { fs, ms ->
        val byFolder = ms.groupBy({ it.folderId }, { it.playlistId })
        fs.map { FolderSummary(it, byFolder[it.id].orEmpty().toSet()) }
    }

public suspend fun Library.createFolder(name: String): Long =
    db.playlists().insertFolder(PlaylistFolder(name = folderName(name), createdAtMillis = clock()))

public suspend fun Library.renameFolder(id: Long, name: String) {
    db.playlists().renameFolder(id, folderName(name))
}

/** Its playlists stay. */
public suspend fun Library.deleteFolder(id: Long) {
    db.playlists().deleteFolder(id)
}

public suspend fun Library.setInFolder(folderId: Long, playlistId: Long, on: Boolean) {
    if (on) {
        db.playlists().insertFolderMembers(listOf(PlaylistFolderMember(folderId, playlistId)))
    } else {
        db.playlists().deleteFolderMember(folderId, playlistId)
    }
}

private fun folderName(name: String): String = name.trim().also { require(it.isNotEmpty()) { "Folder name is blank" } }
