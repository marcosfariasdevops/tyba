package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.checkModulePrefs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class PrefRegistryReflectionTest {
    // why: the module-wide scan loads Android-generated Room signatures that reference SupportSQLiteDatabase, which the JVM SQLite API lacks
    @Test fun everyDeclaredPrefIsListedAndScoped() = runTest {
        checkModulePrefs(Pref::class.java, AllPrefs, CoreFamilies)
    }
}
