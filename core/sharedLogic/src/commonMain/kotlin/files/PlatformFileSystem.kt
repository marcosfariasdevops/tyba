package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileSystem
import okio.Path

/** The device's file system for paths on local storage. */
public expect fun systemFileSystem(): FileSystem

/** Keeps [folder], which exists, and all it holds out of the device's backup where the system would take it (iOS); throws IOException when it cannot. */
internal expect fun excludeFromBackup(folder: Path)
