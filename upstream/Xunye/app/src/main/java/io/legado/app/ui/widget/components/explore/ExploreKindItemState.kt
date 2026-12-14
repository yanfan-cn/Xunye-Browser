package io.legado.app.ui.widget.components.explore

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.ui.main.MainActivity
import kotlinx.coroutines.CoroutineScope

/**
 * 封装 ExploreKind 的展示状态。书源发现/JS 动作已移除，仅保留登录表单等场景的
 * 纯展示与取值。
 */
@Stable
class ExploreKindItemState(
    val kind: ExploreKind,
    val sourceUrl: String?,
    private val scope: CoroutineScope,
    private val activity: AppCompatActivity?,
    private val onRefreshKinds: () -> Unit
) {
    var displayName by mutableStateOf(kind.title)
        internal set

    fun executeAction(action: String?) = Unit

    fun updateValue(value: String, onValueChange: ((String) -> Unit)?) {
        onValueChange?.invoke(value)
    }

    @Composable
    fun ResolveDisplayName(override: String?) {
        LaunchedEffect(override) {
            displayName = override ?: kind.title
        }
    }

    fun showError(error: String) {
        (activity as? MainActivity)?.showTextSheet("ERROR", error)
    }
}

@Composable
fun rememberExploreKindItemState(
    kind: ExploreKind,
    sourceUrl: String?,
    activity: AppCompatActivity?,
    onRefreshKinds: () -> Unit
): ExploreKindItemState {
    val scope = rememberCoroutineScope()
    return remember(kind, sourceUrl, activity) {
        ExploreKindItemState(kind, sourceUrl, scope, activity, onRefreshKinds)
    }
}
