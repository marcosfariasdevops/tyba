package io.gitlab.marcosfariasdev.tyba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.ui.App

private var library: Library? = null

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lib = library ?: openLibrary(applicationContext).also { library = it }
        setContent { App(lib) }
    }
}
