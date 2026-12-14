package io.legado.app.ui.widget.components.sourceEdit

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppTextField
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.ui.widget.components.card.TextCard
import io.legado.app.ui.widget.components.icon.AppIcon
import io.legado.app.ui.widget.components.icon.AppIcons
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.text.AppText

/** 通用规则源编辑字段（RSS 等非书源规则使用）。 */
@androidx.compose.runtime.Immutable
data class SourceEditFieldUi(
    val path: String,
    @StringRes val labelRes: Int? = null,
    val label: String? = null,
    val value: String = "",
)

@Composable
fun SourceEditFieldCard(
    field: SourceEditFieldUi,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val title = field.labelRes?.let { stringResource(it) } ?: field.label.orEmpty()
    GlassCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppText(
                text = title,
                style = LegadoTheme.typography.titleSmall,
            )
            AppText(
                text = field.value.ifBlank { "—" },
                style = LegadoTheme.typography.bodyMedium,
                color = LegadoTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceEditFieldSheet(
    field: SourceEditFieldUi?,
    onDismissRequest: () -> Unit,
    onValueChange: (String, String) -> Unit,
) {
    val title = field?.let {
        it.labelRes?.let { labelRes -> stringResource(labelRes) } ?: it.label.orEmpty()
    }
    AppModalBottomSheet(
        show = field != null,
        onDismissRequest = onDismissRequest,
        title = title,
        animateContentSize = false,
    ) {
        if (field != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                AppTextField(
                    value = field.value,
                    onValueChange = { onValueChange(field.path, it) },
                    label = title,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 24,
                )
            }
        }
    }
}

@Composable
fun SourceEditOptionCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    checked: Boolean? = null,
) {
    GlassCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppText(
                text = title,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .basicMarquee(),
                style = LegadoTheme.typography.labelSmall,
            )
            AnimatedVisibility(
                visible = !subtitle.isNullOrBlank()
            ) {
                TextCard(
                    text = subtitle,
                    backgroundColor = LegadoTheme.colorScheme.surface,
                    cornerRadius = 16.dp
                )
            }
            AnimatedVisibility(
                visible = checked == true
            ) {
                AppIcon(
                    symbol = AppIcons.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(16.dp),
                    tint = LegadoTheme.colorScheme.primary,
                )
            }
        }
    }
}
