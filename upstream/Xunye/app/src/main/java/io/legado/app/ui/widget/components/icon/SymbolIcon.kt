package io.legado.app.ui.widget.components.icon

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class MaterialSymbol(
    @get:DrawableRes val outlined: Int,
    @get:DrawableRes val filled: Int = outlined,
) {
    @DrawableRes
    internal fun drawable(selected: Boolean, direction: LayoutDirection): Int {
        val symbol = if (direction == LayoutDirection.Rtl) rtlSymbol() else this
        return if (selected) symbol.filled else symbol.outlined
    }

    // Keep the same paired symbols as the original controls, including the iOS-style arrows.
    private fun rtlSymbol(): MaterialSymbol = when (this) {
        Symbols.ArrowBack -> Symbols.ArrowForwardIos
        Symbols.ArrowForwardIos -> Symbols.ArrowBack
        Symbols.NavigateBefore -> Symbols.ArrowForward
        Symbols.ArrowForward -> Symbols.NavigateBefore
        Symbols.ArrowLeft -> Symbols.ArrowRight
        Symbols.ArrowRight -> Symbols.ArrowLeft
        Symbols.ChevronRight -> Symbols.ChevronLeft
        Symbols.KeyboardArrowLeft -> Symbols.KeyboardArrowRight
        Symbols.KeyboardArrowRight -> Symbols.KeyboardArrowLeft
        else -> this
    }
}

@Composable
fun SymbolIcon(
    symbol: MaterialSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    filled: Boolean = false,
    size: Dp = 24.dp,
) {
    val drawable = symbol.drawable(filled, LocalLayoutDirection.current)
    val sized = modifier.size(size)
    MaterialIcon(
        painter = painterResource(drawable),
        contentDescription = contentDescription,
        modifier = if (contentDescription == null) sized.semantics { role = Role.Image } else sized,
        tint = tint,
    )
}

@Composable
fun Icon(
    symbol: MaterialSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    filled: Boolean = false,
    size: Dp = 24.dp,
) {
    SymbolIcon(
        symbol = symbol,
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
        filled = filled,
        size = size,
    )
}
