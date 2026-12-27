package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import org.koin.core.module.Module
import org.koin.dsl.module

/** The services beside a video (ADR 0005): skip segments ([SegmentProvider]), vote counts ([VoteProvider]) and DeArrow's lookups ([BrandingCache]). */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val integrationsModule: Module get() = module {
    single { SponsorBlock(get(), get()) }
    single { AniSkip(get(), get(), get(), get()) }
    single<VoteProvider> { ReturnYouTubeDislike(get(), get()) }
    single { BrandingCache(get(), get(BackgroundScope)) }
}
