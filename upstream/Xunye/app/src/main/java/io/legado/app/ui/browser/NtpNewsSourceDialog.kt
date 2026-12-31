package io.legado.app.ui.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.browser.engine.BrowserNtpNews
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.checkBox.AppCheckbox

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NtpNewsSourceDialog(
    initial: BrowserNtpNews.SourceFlags,
    onDismiss: () -> Unit,
    onApply: (BrowserNtpNews.SourceFlags) -> Unit,
) {
    var selectedIds by rememberSaveable(initial) {
        mutableStateOf(initial.sources.map { it.id })
    }
    var followsLanguage by rememberSaveable(initial) { mutableStateOf(initial.automatic) }
    var topicIds by rememberSaveable(initial) { mutableStateOf(initial.topics.map { it.id }) }
    val draft = (if (followsLanguage) {
        BrowserNtpNews.SourceFlags.defaults(initial.edition)
    } else {
        BrowserNtpNews.SourceFlags.fromIds(selectedIds).copy(edition = initial.edition)
    }).copy(topics = BrowserNtpNews.Topic.entries.filterTo(mutableSetOf()) { it.id in topicIds })
    fun resetSources() {
        followsLanguage = true
        selectedIds = BrowserNtpNews.SourceFlags.defaults(initial.edition).sources.map { it.id }
    }
    AppAlertDialog(
        show = true,
        title = stringResource(R.string.x_browser_a_news_sources),
        onDismissRequest = onDismiss,
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.x_browser_a_news_apply),
        onConfirm = {
            if (draft == initial) onDismiss() else onApply(draft)
        },
        content = {
            var expanded by rememberSaveable { mutableStateOf(topicIds.isNotEmpty()) }
            val summary = if (draft.topics.isEmpty()) stringResource(R.string.x_browser_a_news_all)
                else draft.topics.map { stringResource(it.labelRes) }.joinToString(", ")
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(R.string.x_browser_a_news_interests))
            }
            if (expanded) {
                BrowserNtpNews.Group.entries.forEach { group ->
                    Text(stringResource(group.labelRes), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrowserNtpNews.Topic.entries.filter { it.group == group }.forEach { topic ->
                            val chosen = topic.id in topicIds
                            FilterChip(
                                selected = chosen,
                                onClick = { topicIds = if (chosen) topicIds - topic.id else topicIds + topic.id },
                                label = { Text(stringResource(topic.labelRes)) },
                            )
                        }
                    }
                }
                TextButton(onClick = { topicIds = emptyList() }, enabled = topicIds.isNotEmpty()) {
                    Text(stringResource(R.string.x_browser_a_news_clear))
                }
            } else {
                Text(summary, style = MaterialTheme.typography.bodySmall)
            }
            if (topicIds.isNotEmpty()) {
                Text(stringResource(R.string.x_browser_a_news_search_note), style = MaterialTheme.typography.bodySmall)
                if (draft.skipped.isNotEmpty() || draft.partial.isNotEmpty()) {
                    SkippedNewsSources(draft, LegadoTheme.colorScheme.onSurface)
                }
            }
            TextButton(onClick = { resetSources() }, enabled = !followsLanguage) {
                Text(stringResource(if (followsLanguage) R.string.x_browser_a_news_auto else R.string.x_browser_a_news_reset))
            }
            val overseasFirst = initial.edition != BrowserNtpNews.Edition.Simplified
            BrowserNtpNews.Source.entries.sortedBy { it.overseas != overseasFirst }.forEach { source ->
                val checked = source in draft.sources
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = checked, role = Role.Checkbox) { selected ->
                            followsLanguage = false
                            selectedIds = if (selected) selectedIds + source.id else selectedIds - source.id
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppCheckbox(
                        checked = checked,
                        onCheckedChange = null,
                        includeStateSemantics = false,
                    )
                    Text(
                        text = stringResource(source.labelRes),
                        color = LegadoTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
    )
}

@Composable
internal fun SkippedNewsSources(flags: BrowserNtpNews.SourceFlags, color: androidx.compose.ui.graphics.Color) {
    if (flags.skipped.isNotEmpty()) {
        val names = flags.skipped.map { stringResource(it.labelRes) }.joinToString(", ")
        Text(stringResource(R.string.x_browser_a_news_skipped, names), color = color, style = MaterialTheme.typography.bodySmall)
    }
    if (flags.partial.isNotEmpty()) {
        val names = flags.partial.map { stringResource(it.labelRes) }.joinToString(", ")
        Text(stringResource(R.string.x_browser_a_news_partial, names), color = color, style = MaterialTheme.typography.bodySmall)
    }
}
