package io.legado.app.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.ui.widget.components.effect.BgEffectBackground
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import io.legado.app.ui.widget.components.player.rememberCoverDerivedPreset
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton

private val updateSources = listOf(
    R.string.x_feijipan to "https://share.feijipan.com/u/bUUCqQCsU",
    R.string.x_mega_cloud to "https://mega.nz/folder/1Yoy2I6Y#t9-V59Lq6YyeaJDktDviLw",
    R.string.x_github_release to "https://github.com/yanfan-cn/Xunye-Browser/releases",
    R.string.x_sourceforge to "https://sourceforge.net/p/xunye/activity/?page=0&limit=100#6b17bd3be56a797653e92f18",
)

@Composable
internal fun UpdateScreen(onBack: () -> Unit, open: (String) -> Unit) {
    XunyeInfoPage(onBack) { ink ->
        Text(stringResource(R.string.x_update_sources),
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 40.dp, bottom = 12.dp),
            color = ink, style = MaterialTheme.typography.titleSmall)
        InfoLinks(updateSources.map { (label, url) -> stringResource(label) to { open(url) } }, ink)
    }
}

@Composable
internal fun XunyeInfoPage(
    onBack: () -> Unit,
    version: String = appInfo.versionName,
    content: @Composable ColumnScope.(Color) -> Unit,
) {
    val dark = LegadoTheme.isDark
    val navy = Color(0xFF122D58)
    val ink = if (dark) Color(0xFFFEF5E6) else navy
    val base = if (dark) Color(0xFF08162F) else Color(0xFFEAF3FF)
    val preset = rememberCoverDerivedPreset(navy, Color(0xFF315CA8), Color(0xFF1D427C))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
        if (dark) navy else Color(0xFFAECDF6), base,
    )))) {
        BgEffectBackground(
            dynamicBackground = true, isFullSize = true, drawSurface = false,
            customPreset = preset, modifier = Modifier.fillMaxSize(),
            alpha = { if (dark) .84f else .32f },
        ) { Box(Modifier.fillMaxSize()) }
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                base.copy(alpha = .06f), base.copy(alpha = .94f),
            ))).safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(54.dp).padding(start = 8.dp), Alignment.CenterStart) {
                TopBarNavigationButton(onClick = onBack)
            }
            BoxWithConstraints(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                        .padding(horizontal = 16.dp).padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.weight(1f).heightIn(min = 32.dp))
                    Image(
                        painterResource(R.drawable.xunye_update), stringResource(R.string.app_name),
                        Modifier.size(120.dp),
                    )
                    Text(version, Modifier.padding(top = 16.dp),
                        color = ink.copy(alpha = .8f), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    content(ink)
                    Spacer(Modifier.weight(.45f))
                }
            }
        }
    }
}

@Composable
internal fun InfoLinks(links: List<Pair<String, () -> Unit>>, ink: Color) {
    Column(Modifier.clip(RoundedCornerShape(24.dp))
        .background(Color.White.copy(alpha = if (LegadoTheme.isDark) .12f else .65f))) {
        links.forEachIndexed { index, (label, open) ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 20.dp),
                color = ink.copy(alpha = .09f))
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .clickable(role = Role.Button, onClick = open)
                .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = ink, style = MaterialTheme.typography.bodyLarge)
                SymbolIcon(Symbols.ArrowForwardIos, contentDescription = null,
                    size = 16.dp, tint = ink.copy(alpha = .8f))
            }
        }
    }
}
