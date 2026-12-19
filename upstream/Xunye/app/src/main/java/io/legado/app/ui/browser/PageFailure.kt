package io.legado.app.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols

@Composable
internal fun PageFailure(modifier: Modifier, retry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(colors.surface).pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent() }
    }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(80.dp).background(colors.primaryContainer, CircleShape), Alignment.Center) {
                SymbolIcon(Symbols.Language, contentDescription = null, size = 40.dp,
                    tint = colors.onPrimaryContainer)
                Box(Modifier.align(Alignment.BottomEnd).size(32.dp)
                    .background(colors.surface, CircleShape), Alignment.Center) {
                    SymbolIcon(Symbols.Warning, contentDescription = null, size = 24.dp, tint = colors.error)
                }
            }
            Text(stringResource(R.string.x_page_failed), Modifier.padding(vertical = 20.dp),
                style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Button(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) {
                SymbolIcon(Symbols.Refresh, contentDescription = null, size = 20.dp,
                    tint = colors.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.x_reload_page))
            }
        }
    }
}
