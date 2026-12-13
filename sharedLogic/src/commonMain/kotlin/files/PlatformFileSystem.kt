package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileSystem

/** The device's file system for paths on local storage. */
public expect fun systemFileSystem(): FileSystem
