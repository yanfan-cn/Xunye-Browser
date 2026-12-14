package io.legado.app.ui.rss.source.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.model.Debug
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.fadingEdge
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.utils.LogUtils
import java.util.Date

/** RSS 规则调试的状态与日志条目（书源调试已移除，仅保留 RSS）。 */
enum class RssDebugStatus { Loading, Idle, Running, Success, Failed, Cancelled }
enum class RssDebugFilter { All, Messages, Sources, Errors }

@Immutable
data class RssDebugEntryUi(
    val id: Long,
    val kind: Debug.EventKind,
    val message: String,
    val timestamp: Long,
    val elapsedMillis: Long,
)

@Composable
fun DebugChipRow(content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        modifier = Modifier
            .fillMaxWidth()
            .fadingEdge(state, gradientWidth = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun DebugEntryCard(
    entry: RssDebugEntryUi,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val containerColor = when (entry.kind) {
        Debug.EventKind.Message -> LegadoTheme.colorScheme.surfaceContainerHigh
        Debug.EventKind.SearchSource,
        Debug.EventKind.InfoSource,
        Debug.EventKind.TocSource,
        Debug.EventKind.ContentSource -> LegadoTheme.colorScheme.primaryContainer
        Debug.EventKind.Error -> LegadoTheme.colorScheme.errorContainer
        Debug.EventKind.Completed -> LegadoTheme.colorScheme.tertiaryContainer
    }
    val accentColor = when (entry.kind) {
        Debug.EventKind.Message -> LegadoTheme.colorScheme.onSurfaceVariant
        Debug.EventKind.SearchSource,
        Debug.EventKind.InfoSource,
        Debug.EventKind.TocSource,
        Debug.EventKind.ContentSource -> LegadoTheme.colorScheme.onPrimaryContainer
        Debug.EventKind.Error -> LegadoTheme.colorScheme.onErrorContainer
        Debug.EventKind.Completed -> LegadoTheme.colorScheme.onTertiaryContainer
    }
    GlassCard(
        modifier = modifier,
        onClick = onClick,
        containerColor = containerColor,
        contentColor = accentColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AppText(
                    text = entry.kind.title,
                    style = LegadoTheme.typography.labelMedium,
                    color = accentColor,
                )
                AppText(
                    text = "+%.3fs".format(entry.elapsedMillis / 1000.0),
                    style = LegadoTheme.typography.labelSmall,
                    color = LegadoTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppText(
                text = entry.message,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = LegadoTheme.typography.bodySmall,
            )
            AppText(
                text = LogUtils.logTimeFormat.format(Date(entry.timestamp)),
                style = LegadoTheme.typography.labelSmall,
                color = LegadoTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal val Debug.EventKind.title: String
    @Composable get() = stringResource(
        when (this) {
            Debug.EventKind.Message -> R.string.x_book_import_steps
            Debug.EventKind.SearchSource -> R.string.x_book_import_kind_search_source
            Debug.EventKind.InfoSource -> R.string.x_book_import_kind_info_source
            Debug.EventKind.TocSource -> R.string.x_book_import_kind_toc_source
            Debug.EventKind.ContentSource -> R.string.x_book_import_kind_content_source
            Debug.EventKind.Error -> R.string.x_book_import_error
            Debug.EventKind.Completed -> R.string.x_book_import_completed
        }
    )
