package io.legado.app.ui.rss.source.debug

import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.model.Debug
import io.legado.app.ui.about.MarkdownSheet
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppFloatingActionButton
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.AppTextField
import io.legado.app.ui.widget.components.EmptyMessage
import io.legado.app.ui.widget.components.button.ToggleChip
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import io.legado.app.ui.widget.components.topbar.TopBarActionButton
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton

@Composable
fun RssSourceDebugScreen(
    state: RssSourceDebugUiState,
    onIntent: (RssSourceDebugIntent) -> Unit,
    onBack: () -> Unit
) {
    val scroll = GlassTopAppBarDefaults.defaultScrollBehavior();
    val list = rememberLazyListState()
    val visibleExamples = remember(state.examples, state.target) {
        state.examples.filter { it.target == state.target }.take(8)
    }
    val shown = state.entries.filter {
        when (state.filter) {
            RssDebugFilter.All -> true
            RssDebugFilter.Messages -> it.kind == Debug.EventKind.Message || it.kind == Debug.EventKind.Completed
            RssDebugFilter.Sources -> it.kind.isSourcePayload
            RssDebugFilter.Errors -> it.kind == Debug.EventKind.Error
        }
    }
    LaunchedEffect(shown.size) {
        if (state.status == RssDebugStatus.Running && shown.isNotEmpty()) list.animateScrollToItem(
            shown.lastIndex
        )
    }
    AppScaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            GlassMediumFlexibleTopAppBar(
                title = stringResource(R.string.x_rss_debug_title),
                navigationIcon = { TopBarNavigationButton(onClick = onBack) },
                actions = {
                    TopBarActionButton(
                        { onIntent(RssSourceDebugIntent.Clear) },
                        Symbols.ClearAll,
                        stringResource(R.string.x_rss_clear_log)
                    )
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            AppFloatingActionButton(
                onClick = { onIntent(if (state.status == RssDebugStatus.Running) RssSourceDebugIntent.Stop else RssSourceDebugIntent.Start) },
                icon = if (state.status == RssDebugStatus.Running) Symbols.Stop else Symbols.PlayArrow,
                tooltipText = if (state.status == RssDebugStatus.Running) {
                    stringResource(R.string.x_rss_stop)
                } else {
                    stringResource(R.string.x_rss_start_debug)
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = list, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                16.dp,
                padding.calculateTopPadding() + 12.dp,
                16.dp,
                padding.calculateBottomPadding() + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("controls") {
                GlassCard {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            AppText(
                                text = state.sourceName,
                                style = LegadoTheme.typography.labelMediumEmphasized,
                            )
                        }
                        DebugChipRow {
                            items(RssSourceDebugTarget.entries, key = { it.name }) { target ->
                                ToggleChip(
                                    target.label,
                                    state.target == target,
                                    { onIntent(RssSourceDebugIntent.SelectTarget(target)) })
                            }
                        }
                        AppTextField(
                            value = state.query,
                            onValueChange = { onIntent(RssSourceDebugIntent.SetQuery(it)) },
                            modifier = Modifier.fillMaxWidth(),
                            label = state.target.hint,
                            maxLines = 4,
                        )
                        if (visibleExamples.isNotEmpty()) {
                            DebugChipRow {
                                items(visibleExamples, key = { "${it.target}:${it.value}" }) { example ->
                                    ToggleChip(
                                        example.title,
                                        state.query == example.value,
                                        { onIntent(RssSourceDebugIntent.UseExample(example)) })
                                }
                            }
                        }
                    }
                }
            }
            item("filters") {
                DebugChipRow {
                    items(RssDebugFilter.entries, key = { it.name }) { filter ->
                        ToggleChip(
                            filter.label,
                            state.filter == filter,
                            { onIntent(RssSourceDebugIntent.SelectFilter(filter)) })
                    }
                }
            }
            if (shown.isEmpty()) item("empty") {
                EmptyMessage(
                    message = stringResource(R.string.x_rss_debug_input_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                )
            }
            items(shown, key = { it.id }) { entry ->
                DebugEntryCard(
                    entry = entry,
                    modifier = Modifier.animateItem(),
                    onClick = { onIntent(RssSourceDebugIntent.ShowEntry(entry.id)) },
                )
            }
        }
    }
    val selected = state.entries.firstOrNull { it.id == state.selectedEntryId }
    MarkdownSheet(
        show = selected != null,
        title = stringResource(R.string.x_rss_log_details),
        content = selected?.message.orEmpty(),
        onDismissRequest = { onIntent(RssSourceDebugIntent.DismissEntry) },
    )
}

private val RssSourceDebugTarget.label: String
    @Composable get() = stringResource(
        when (this) {
            RssSourceDebugTarget.Search -> R.string.x_rss_search
            RssSourceDebugTarget.Sort -> R.string.x_rss_target_sort
            RssSourceDebugTarget.Content -> R.string.x_rss_target_content
        }
    )

private val RssSourceDebugTarget.hint: String
    @Composable get() = stringResource(
        when (this) {
            RssSourceDebugTarget.Search -> R.string.x_rss_search_keyword
            RssSourceDebugTarget.Sort -> R.string.x_rss_sort_url_hint
            RssSourceDebugTarget.Content -> R.string.x_rss_content_url_hint
        }
    )

private val RssDebugFilter.label: String
    @Composable get() = stringResource(
        when (this) {
            RssDebugFilter.All -> R.string.x_rss_filter_all
            RssDebugFilter.Messages -> R.string.x_rss_filter_messages
            RssDebugFilter.Sources -> R.string.x_rss_filter_sources
            RssDebugFilter.Errors -> R.string.x_rss_filter_errors
        }
    )
