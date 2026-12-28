// why: in the light gate :sharedUI:jvmTest is run in halves, on a runner each (#2249). UI_TEST_SHARD says which half this run keeps; a
// class goes by the hash of its file's name up to the first '$', so every class is in exactly one half, with its nested classes, and a new
// test needs no list
gradle.lifecycle.beforeProject {
    if (path != ":sharedUI") return@beforeProject
    val shard = providers.environmentVariable("UI_TEST_SHARD")
    tasks.withType<Test>().configureEach {
        if (name != "jvmTest" || !shard.isPresent) return@configureEach
        val kept = shard.get().toInt()
        exclude(
            Spec<FileTreeElement> { element ->
                !element.isDirectory && element.name.endsWith(".class") &&
                    Math.floorMod(element.name.removeSuffix(".class").substringBefore('$').hashCode(), 2) != kept
            },
        )
    }
}
