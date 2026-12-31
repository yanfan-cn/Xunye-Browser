package io.legado.app.ui.book.manga

import io.legado.app.ui.widget.components.icon.MaterialSymbol
import io.legado.app.ui.widget.components.icon.Symbols
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.reader.ReaderMenuActionSquare

private data class PageMenuAction(
    val label: String,
    val icon: MaterialSymbol,
    val intent: MangaReaderIntent,
)

@Composable
internal fun MangaReaderPageActionsSheet(
    hasSpread: Boolean,
    onIntent: (MangaReaderIntent) -> Unit,
) {
    AppModalBottomSheet(
        show = true,
        onDismissRequest = { onIntent(MangaReaderIntent.DismissSheet) },
        contentPaddingEnabled = false,
    ) {
        val actions = buildList {
            add(
                PageMenuAction(
                    stringResource(R.string.save_image), Symbols.Save,
                    MangaReaderIntent.ExecutePageAction(MangaPageAction.SAVE)
                )
            )
            add(
                PageMenuAction(
                    stringResource(R.string.share), Symbols.Share,
                    MangaReaderIntent.ExecutePageAction(MangaPageAction.SHARE)
                )
            )
            add(
                PageMenuAction(
                    stringResource(R.string.copy_text), Symbols.ContentCopy,
                    MangaReaderIntent.ExecutePageAction(MangaPageAction.COPY)
                )
            )
            add(
                PageMenuAction(
                    stringResource(R.string.manga_reader_set_cover), Symbols.Image,
                    MangaReaderIntent.ExecutePageAction(MangaPageAction.SET_COVER)
                )
            )
            if (hasSpread) {
                add(
                    PageMenuAction(
                        stringResource(R.string.manga_reader_save_spread), Symbols.Save,
                        MangaReaderIntent.ExecutePageAction(MangaPageAction.SAVE_SPREAD)
                    )
                )
                add(
                    PageMenuAction(
                        stringResource(R.string.manga_reader_share_spread), Symbols.Share,
                        MangaReaderIntent.ExecutePageAction(MangaPageAction.SHARE_SPREAD)
                    )
                )
                add(
                    PageMenuAction(
                        stringResource(R.string.manga_reader_copy_spread),
                        Symbols.ContentCopy,
                        MangaReaderIntent.ExecutePageAction(MangaPageAction.COPY_SPREAD)
                    )
                )
            }
        }
        Column(Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)) {
            actions.chunked(4).forEach { rowActions ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowActions.forEach { action ->
                        ReaderMenuActionSquare(
                            action.icon,
                            action.label,
                            Modifier.weight(1f),
                            onClick = { onIntent(action.intent) },
                        )
                    }
                    repeat(4 - rowActions.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
