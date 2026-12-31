package io.legado.app.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.legado.app.domain.model.settings.AppUiConfiguration
import io.legado.app.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.robolectric.Shadows.shadowOf
import java.time.Duration

// A paused Robolectric looper alone does not guarantee a Choreographer callback
// after another activity is torn down. Advance the same clock for the host and its dialogs.
internal class TestControlFrames {
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + clock)
    val recomposer = Recomposer(scope.coroutineContext)
    private var nanos = 0L

    init {
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
    }

    fun close() {
        recomposer.cancel()
        scope.cancel()
    }

    fun layout(view: View) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat(5) {
            Snapshot.sendApplyNotifications()
            looper.idle()
            nanos += 16_000_000
            clock.sendFrame(nanos)
            Snapshot.sendApplyNotifications()
            looper.idleFor(Duration.ofMillis(16))
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
    }
}

internal fun ComponentActivity.setTestControls(content: @Composable () -> Unit): TestControlFrames {
    val frames = TestControlFrames()
    lifecycle.addObserver(LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_DESTROY) frames.close()
    })
    setContent(parent = frames.recomposer) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            AppTheme(AppUiConfiguration(), applyBackground = false, content = content)
        }
    }
    return frames
}

internal fun View.controlsNamed(label: String): List<SemanticsConfiguration> = when (this) {
    is ViewRootForTest -> semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
        .map { it.config }
        .filter {
            label in it.getOrElse(SemanticsProperties.ContentDescription) { emptyList() } ||
                it.getOrElse(SemanticsProperties.Text) { emptyList() }.any { text -> text.text == label }
        }
    is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).controlsNamed(label) }
    else -> emptyList()
}
