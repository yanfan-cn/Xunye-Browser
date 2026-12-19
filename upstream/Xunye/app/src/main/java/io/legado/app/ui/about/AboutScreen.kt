package io.legado.app.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import io.legado.app.ui.main.XunyeInfoPage
import io.legado.app.ui.main.InfoLinks
import io.legado.app.R
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.log.CrashLogSheet
import kotlinx.coroutines.delay

@Composable
fun AboutScreen(
    state: AboutUiState,
    onIntent: (AboutIntent) -> Unit,
    onBack: () -> Unit = {},
    versionName: String = appInfo.versionName,
) {
    val privacyPolicyTitle = stringResource(R.string.about_privacy_policy_title)
    val licenseTitle = stringResource(R.string.about_license_title)
    val disclaimerTitle = stringResource(R.string.about_disclaimer_title)
    val contributorsUrl = stringResource(R.string.contributors_url)
    XunyeInfoPage(onBack, versionName) { ink ->
        Text(
            stringResource(R.string.about_description),
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            color = ink,
            textAlign = TextAlign.Center,
            style = LegadoTheme.typography.bodyLarge,
        )
        InfoLinks(listOf(
            stringResource(R.string.x_repository) to { onIntent(AboutIntent.OpenUrl(contributorsUrl)) },
            stringResource(R.string.privacy_policy) to {
                onIntent(AboutIntent.ShowMdFile(privacyPolicyTitle, "privacyPolicy.md"))
            },
            stringResource(R.string.license) to { onIntent(AboutIntent.ShowMdFile(licenseTitle, "LICENSE.md")) },
            stringResource(R.string.disclaimer) to {
                onIntent(AboutIntent.ShowMdFile(disclaimerTitle, "disclaimer.md"))
            },
        ), ink)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AboutSocialPlatform.entries.forEach { platform ->
                SocialIconButton(platform) {
                    if (platform.appUri.isEmpty()) onIntent(AboutIntent.OpenUrl(platform.webUrl))
                    else onIntent(AboutIntent.OpenSocial(platform))
                }
            }
        }
    }
    AboutOverlays(state, onIntent)
}

@Composable
private fun SocialIconButton(
    platform: AboutSocialPlatform,
    onClick: () -> Unit,
) {
    val label = stringResource(platform.labelRes)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(platform.iconRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun AboutOverlays(
    state: AboutUiState,
    onIntent: (AboutIntent) -> Unit,
) {
    val currentSheet = state.sheet
    var renderedSheet by remember { mutableStateOf<AboutSheet>(AboutSheet.None) }
    LaunchedEffect(currentSheet) {
        if (currentSheet is AboutSheet.None) {
            delay(300)
            renderedSheet = AboutSheet.None
        } else {
            renderedSheet = currentSheet
        }
    }

    when (val sheet = renderedSheet) {
        is AboutSheet.None -> Unit
        is AboutSheet.Markdown -> MarkdownSheet(
            show = currentSheet is AboutSheet.Markdown,
            title = sheet.title,
            content = sheet.content,
            onDismissRequest = { onIntent(AboutIntent.DismissSheet) },
        )

        is AboutSheet.CrashLogs -> CrashLogSheet(
            show = currentSheet is AboutSheet.CrashLogs,
            logFiles = state.crashLogFiles,
            onDismissRequest = { onIntent(AboutIntent.DismissSheet) },
            onReadFile = { onIntent(AboutIntent.ReadCrashFile(it)) },
            onClear = { onIntent(AboutIntent.ClearCrashLogs) },
        )
    }
}
