package io.gitlab.marcosfariasdev.tyba.sharedui.core

/** What a section's bar shows: its title, and a Back arrow where the sections are a separate page. */
internal class SectionBar(val title: String, val onBack: (() -> Unit)?)
