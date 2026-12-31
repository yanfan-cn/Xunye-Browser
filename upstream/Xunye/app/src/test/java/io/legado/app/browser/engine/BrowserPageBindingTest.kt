package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserPageBindingTest {
    @Test
    fun restoredNavigationAndLateDisposalTargetOnlyTheCurrentScreen() {
        val binding = BrowserPageBinding()
        val calls = mutableListOf<String>()
        fun screen(label: String) = BrowserPageCallbacks(
            onPageFinishedExtra = { url, _ -> calls.add("$label/$url") },
            onTitleChanged = { _, title -> calls.add("$label/$title") },
        )
        val original = screen("first")
        val restored = screen("restored")
        binding.bind(original)
        binding.current.onPageFinishedExtra?.invoke("one", "")
        binding.bind(restored)
        binding.unbind(original)
        binding.current.onPageFinishedExtra?.invoke("two", "")
        binding.current.onTitleChanged?.invoke("two", "title")
        binding.unbind(restored)
        binding.current.onPageFinishedExtra?.invoke("after-close", "")
        assertEquals(listOf("first/one", "restored/two", "restored/title"), calls)
    }
}
