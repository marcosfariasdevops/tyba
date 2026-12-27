package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run

/** The text, image or rule of one whole [block] as the scroll column shows it: the page's styles, indents and gaps, with the gap above. */
@Composable
fun BookBlock(
    book: OpenedBook,
    block: Block,
    style: BookStyle,
    onLink: (Run) -> Unit,
    modifier: Modifier = Modifier,
    imageMaxHeight: Dp = 560.dp,
    blockStart: Int = 0,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    source: String? = null,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = style.maxColumn).fillMaxWidth().padding(horizontal = style.margin).padding(top = style.gapBefore(block))) {
            when (block) {
                is Block.Image -> BookImage(book, block, maxWidth, imageMaxHeight, source = source)

                Block.Rule -> Box(Modifier.fillMaxWidth().height(style.paragraphGap)) { HorizontalDivider(Modifier.align(Alignment.Center)) }

                else -> {
                    val text = remember(block, style, onLink) { block.annotated(style, onLink) }
                    BookInteractiveText(
                        text,
                        style.textStyleFor(block),
                        blockStart,
                        block.prefixLength(),
                        Modifier.fillMaxWidth().padding(start = style.indentOf(block)),
                        onTextLayout = onTextLayout,
                    )
                }
            }
        }
    }
}
