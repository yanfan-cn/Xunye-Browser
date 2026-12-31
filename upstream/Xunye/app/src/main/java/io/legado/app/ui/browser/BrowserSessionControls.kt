package io.legado.app.ui.browser

import io.legado.app.R
import io.legado.app.ui.widget.components.icon.MaterialSymbol
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousCapsule
import io.legado.app.browser.engine.BrowserVideoOffer
import io.legado.app.ui.browser.video.VideoDurationProbe
import androidx.compose.ui.platform.LocalConfiguration
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.progressIndicator.AppCircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect

/** SPEC-094: short status above bottom chrome, 24dp corners. */
@Composable
internal fun ChromeSnackBar(message: String) {
    val scheme = LegadoTheme.colorScheme
    Text(
        text = message,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.inverseSurface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        color = scheme.inverseOnSurface,
        fontSize = 14.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhoneWebChromeIcon(
    icon: MaterialSymbol,
    description: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    menu: (@Composable () -> Unit)? = null,
) {
    val scheme = LegadoTheme.colorScheme
    val slot = TabletBrowserLayout.PhoneWebIconSlotDp.dp
    Box(
        modifier = Modifier.size(slot),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(slot)
                // SPEC-199: 涟漪随 32dp 图标槽圆形（替代 SPEC-198 统一 24dp）。
                .clip(CircleShape)
                .then(
                    if (onLongClick != null) {
                        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                    } else {
                        Modifier.clickable(onClick = onClick)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            SymbolIcon(
                icon,
                contentDescription = description,
                tint = scheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        menu?.invoke()
    }
}

/**
 * SPEC-149: 阅读提取加载胶囊——无遮罩；胶囊本体吞掉点击（不透传网页），取消键可用。
 * SPEC-259: [label] 净读「加载中」/ 页内翻译「翻译中」。
 */
@Composable
internal fun ReaderLoadingCapsule(
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.x_browser_b_loading_label),
) {
    val scheme = LegadoTheme.colorScheme
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(ContinuousCapsule)
            .background(scheme.surfaceContainerHigh, ContinuousCapsule)
            .clickable(onClick = onCancel),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppCircularProgressIndicator(
            modifier = Modifier
                .padding(start = 14.dp)
                .size(18.dp),
            strokeWidth = 2.dp,
        )
        Text(
            label,
            color = scheme.onSurface,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
            SymbolIcon(
                Symbols.Close,
                contentDescription = stringResource(R.string.cancel),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * SPEC-217: collapsed 净视 ball — left expands full capsule, right plays.
 */
@Composable
internal fun VideoPlayerCollapsedBall(
    onExpand: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LegadoTheme.colorScheme
    Row(
        modifier = modifier
            .clip(ContinuousCapsule)
            .background(scheme.surface)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(onClick = onExpand, modifier = Modifier.size(40.dp)) {
            SymbolIcon(
                Symbols.ArrowBack,
                contentDescription = stringResource(R.string.x_browser_b_expand_video_capsule),
                tint = scheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onPlay, modifier = Modifier.size(40.dp)) {
            SymbolIcon(
                Symbols.MotionPlay,
                contentDescription = stringResource(R.string.x_browser_b_cd_play),
                tint = scheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * SPEC-135/136: mini capsule (~75% width) — Play / Audio / PiP / Close.
 * Icons enlarged (32/28); capsule width unchanged.
 */
@Composable
internal fun VideoPlayerPromptCapsule(
    onPlay: () -> Unit,
    onAudioOnly: () -> Unit,
    onPip: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** SPEC-136: phone ~0.75; tablet corner can be narrower. */
    widthFraction: Float = 0.75f,
    /**
     * SPEC-201: 紧凑高度——按钮 48→44dp、上下留白 8→6dp（高 64→56dp）。
     * 手机横屏（操作者指定降高）与平板（0.315 宽下多视频 5 键防溢出）启用。
     */
    compact: Boolean = false,
    /** SPEC-145 R6: 页面检测到多个视频时显示列表键，菜单宽度与胶囊一致。 */
    showPlaylist: Boolean = false,
    playlist: List<BrowserVideoOffer> = emptyList(),
    onPlayOffer: (BrowserVideoOffer) -> Unit = {},
) {
    val scheme = LegadoTheme.colorScheme
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val capsuleWidth = screenWidth * widthFraction
    // SPEC-145 R6: 多视频列表菜单。
    var playlistMenuOpen by remember { mutableStateOf(false) }
    // SPEC-319: 列表打开时探测并显示每条视频时长。
    val playlistDurations = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    LaunchedEffect(playlist, playlistMenuOpen) {
        if (!playlistMenuOpen) return@LaunchedEffect
        playlist.take(12).forEach { entry ->
            if (playlistDurations.containsKey(entry.url)) return@forEach
            val ms = io.legado.app.ui.browser.video.VideoDurationProbe.probe(entry.url, entry.headers)
            if (ms != null && ms > 0L) playlistDurations[entry.url] = ms
        }
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .width(capsuleWidth)
                .clip(ContinuousCapsule)
            // SPEC-215 A: 与网页顶栏同色 surface。
            .background(scheme.surface)
                // SPEC-201: compact 高 56dp（原 64dp）。
                .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(
                onClick = onPlay,
                // SPEC-201: compact 按钮 44dp（原最小触控 48dp）。
                modifier = Modifier.size(if (compact) 44.dp else 48.dp),
            ) {
                SymbolIcon(
                    Symbols.MotionPlay,
                    contentDescription = stringResource(R.string.x_browser_b_cd_play),
                    tint = scheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(
                onClick = onAudioOnly,
                modifier = Modifier.size(if (compact) 44.dp else 48.dp),
            ) {
                SymbolIcon(
                    Symbols.Headphones,
                    contentDescription = stringResource(R.string.x_browser_b_cd_audio),
                    tint = scheme.onSurface,
                    modifier = Modifier.size(28.dp),
                )
            }
            IconButton(
                onClick = onPip,
                modifier = Modifier.size(if (compact) 44.dp else 48.dp),
            ) {
                SymbolIcon(
                    Symbols.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.x_browser_b_cd_pip),
                    tint = scheme.onSurface,
                    modifier = Modifier.size(28.dp),
                )
            }
            // SPEC-145 R6: 多视频列表键（菜单现锚定胶囊底边中点，见下方）。
            if (showPlaylist && playlist.size > 1) {
                IconButton(
                    onClick = { playlistMenuOpen = true },
                    modifier = Modifier.size(if (compact) 44.dp else 48.dp),
                ) {
                    SymbolIcon(
                        Symbols.PlaylistPlay,
                        contentDescription = stringResource(R.string.x_browser_b_cd_playlist),
                        tint = scheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(if (compact) 44.dp else 48.dp),
            ) {
                SymbolIcon(
                    Symbols.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        // SPEC-147 R5: 列表菜单锚定胶囊底边中点（隐形零宽 anchor），x 偏移 -半胶囊宽，
        // 展开后水平居中、左右边缘与胶囊对齐；宽度仍=胶囊宽。
        if (showPlaylist && playlist.size > 1) {
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                DropdownMenu(
                    expanded = playlistMenuOpen,
                    onDismissRequest = { playlistMenuOpen = false },
                    offset = DpOffset(-capsuleWidth / 2, 0.dp),
                    modifier = Modifier.width(capsuleWidth),
                    // SPEC-147 R4: M3 Expressive 圆角。
                    shape = RoundedCornerShape(24.dp),
                ) {
                    playlist.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                // SPEC-319: 胶囊列表直接显示时长。
                                androidx.compose.foundation.layout.Column {
                                    Text(
                                        text = item.title.ifBlank {
                                            Uri.parse(item.url).host ?: item.url
                                        },
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    io.legado.app.ui.browser.video.VideoDurationProbe
                                        .format(
                                            playlistDurations[item.url]
                                                ?: VideoDurationProbe.cached(item.url),
                                        )
                                        ?.let { label ->
                                            Text(
                                                text = label,
                                                color = scheme.onSurfaceVariant,
                                                fontSize = 11.sp,
                                            )
                                        }
                                }
                            },
                            onClick = {
                                playlistMenuOpen = false
                                onPlayOffer(item)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** SPEC-066: bottom-chrome download notice (~5s), right action opens downloads. */
@Composable
internal fun DownloadBannerBar(
    fileName: String,
    onOpenDownloads: () -> Unit,
) {
    val scheme = LegadoTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolIcon(
            Symbols.Download,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.x_browser_b_download_started_banner),
                color = scheme.onSurface,
                fontSize = 14.sp,
                maxLines = 1,
            )
            Text(
                fileName,
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onOpenDownloads) {
            Text(stringResource(R.string.x_browser_b_view))
        }
    }
}

@Composable
internal fun BrowserChromeIconButton(
    symbol: MaterialSymbol,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = LegadoTheme.colorScheme.onSurface,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        SymbolIcon(
            symbol = symbol,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp),
            tint = tint,
        )
    }
}

/** SPEC-119: Chrome-style find-in-page bar above the bottom chrome. */
@Composable
internal fun BrowserFindInPageBar(
    query: String,
    matchLabel: String,
    onQueryChange: (String) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
) {
    val scheme = LegadoTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        stringResource(R.string.x_browser_b_find_hint),
                        color = scheme.onSurfaceVariant,
                        fontSize = 15.sp,
                    )
                }
                inner()
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext() }),
        )
        if (matchLabel.isNotEmpty()) {
            Text(
                matchLabel,
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        IconButton(onClick = onPrev) {
            SymbolIcon(Symbols.KeyboardArrowUp, contentDescription = stringResource(R.string.previous))
        }
        IconButton(onClick = onNext) {
            SymbolIcon(Symbols.KeyboardArrowDown, contentDescription = stringResource(R.string.next))
        }
        IconButton(onClick = onClose) {
            SymbolIcon(Symbols.Close, contentDescription = stringResource(R.string.close))
        }
    }
}

/** SPEC-131: resolve Activity from Compose LocalContext (may be wrapped). */
