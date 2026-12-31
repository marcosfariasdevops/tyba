package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

/**
 * A MyAnimeList XML list in [text], of manga when [comics], else of anime, with how many [works] it has and the ones left out, but for
 * those the content gate hides.
 */
public class MalExport(public val text: String, public val comics: Boolean, public val works: Int, public val notExported: List<NotExported>)
