package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import okio.Path
import okio.Path.Companion.toPath

internal fun fakeHost(dir: Path, manifestsOn: Boolean = false): FakeDownloadHost = FakeDownloadHost(
    locations = listOf(DownloadLocation((dir / "a").toString()), DownloadLocation((dir / "b").toString(), "SD")),
    manifestsOn = manifestsOn,
)

internal fun testFile(path: String): Path = path.toPath()

internal fun testFile(parent: Path, child: String): Path = parent / child

internal fun testFile(parent: Path, child: Path): Path = parent / child

internal fun testFile(parent: String, child: String): Path = parent.toPath() / child

internal val Path.path: String get() = toString()

internal fun Path.toOkioPath(): Path = this

internal fun Path.delete(): Boolean = deleteQuietly()

internal fun Path.deleteRecursively(): Boolean = deleteTree()

internal fun Path.list(): List<String> = children().map { it.name }

internal fun Path.listFiles(): List<Path> = children()

internal fun Path.length(): Long = size()

internal val Path.parentFile: Path? get() = parent
