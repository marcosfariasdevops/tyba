package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagedList
import kotlinx.coroutines.flow.MutableStateFlow

/** A [PagedList] whose state a test sets directly; [nearEnds] counts the calls to [nearEnd]. */
public class FakePaged(loaded: Int, more: Boolean = true) : PagedList {
    override val end: MutableStateFlow<ListEnd> = MutableStateFlow(ListEnd.AUTO)
    override val loaded: MutableStateFlow<Int> = MutableStateFlow(loaded)
    override val more: MutableStateFlow<Boolean> = MutableStateFlow(more)
    public var nearEnds: Int = 0
    override fun nearEnd() {
        nearEnds++
    }
    override fun loadMore() {}
}
