package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BrowserTabManagerTest {
    @Test
    fun confirmedExitDropsAllPrivateTabsAndPreservesRegularPage() {
        BrowserTabManager.openUrlInActive("https://example.org/normal", omniboxLabel = "normal")
        BrowserTabManager.setTabLocked(BrowserTabManager.activeTabId.value, true)
        BrowserTabManager.clearActiveToNtp()
        val regular = BrowserTabManager.tabs.value
        BrowserTabManager.setActiveIncognito(true)
        val privateId = BrowserTabManager.activeTabId.value
        BrowserTabManager.openUrlInActive("https://example.org/private", omniboxLabel = "private")
        BrowserTabManager.setTabLocked(privateId, true)
        BrowserTabManager.openNewTab("https://example.org/second", incognito = true)
        assertEquals(2, BrowserTabManager.tabs.value.count { it.incognito })
        assertEquals(regular, BrowserTabManager.tabs.value.filterNot { it.incognito })
        BrowserTabManager.setActiveIncognito(false)
        BrowserTabManager.updateActiveMeta("https://example.org/late", "late", privateId)
        val home = requireNotNull(BrowserTabManager.activeTab())
        assertTrue(home.showHome && !home.incognito && home.url == null && home.omniboxLabel == null)
        assertEquals(regular + home, BrowserTabManager.tabs.value)
    }

    @Test
    fun explicitModeSwitchNeverRelabelsExistingPage() {
        val regular = BrowserTabManager.activeTab()
        BrowserTabManager.openUrlInActive("https://example.org/private", incognito = true)
        val privateTab = requireNotNull(BrowserTabManager.activeTab())
        assertTrue(privateTab.incognito && privateTab.id != regular?.id)
        BrowserTabManager.openUrlInActive("https://example.org/public", incognito = false)
        assertEquals(privateTab, BrowserTabManager.tabs.value.single { it.incognito })
    }

    @Test
    fun closeSegmentAndGoHomePreservesLockedAndOtherSegment() {
        val locked = BrowserTabManager.activeTabId.value
        BrowserTabManager.setTabLocked(locked, true)
        BrowserTabManager.openNewTab(url = "https://example.org")
        val other = BrowserTabManager.openNewTab(incognito = true)
        assertTrue(BrowserTabManager.closeAllOfMode(false, returnHome = true))
        val home = requireNotNull(BrowserTabManager.activeTab())
        assertTrue(home.showHome && !home.incognito && home.url == null)
        assertEquals(setOf(locked, other, home.id), BrowserTabManager.tabs.value.map { it.id }.toSet())
    }

    @Test
    fun closingIncognitoSegmentReturnsToIncognitoHome() {
        BrowserTabManager.openNewTab("https://example.org", incognito = true)
        assertTrue(BrowserTabManager.closeAllOfMode(true, returnHome = true))
        val home = requireNotNull(BrowserTabManager.activeTab())
        assertTrue(home.incognito && home.showHome)
    }


    @Before
    fun resetTabs() {
        BrowserTabManager.closeAll(keepLocked = false)
    }

    @Test
    fun closeAllLeavesSingleHomeTab() {
        // SPEC-234: 不允许 0 标签——closeAll 后保底一个主页标签。
        BrowserTabManager.openNewTab(select = true)
        BrowserTabManager.openNewTab(select = false)
        BrowserTabManager.closeAll()
        assertEquals(1, BrowserTabManager.tabs.value.size)
        val home = BrowserTabManager.tabs.value.first()
        assertTrue(home.showHome)
        assertTrue(home.url.isNullOrBlank())
        assertEquals(home.id, BrowserTabManager.activeTabId.value)
    }

    @Test
    fun closeLastTabResetsToHomeTab() {
        // SPEC-234: 关闭最后一个标签 → 重置为主页标签，而非空列表。
        val id = BrowserTabManager.openNewTab(select = true)
        BrowserTabManager.close(id)
        assertEquals(1, BrowserTabManager.tabs.value.size)
        assertTrue(BrowserTabManager.tabs.value.first().showHome)
    }

    @Test
    fun closeAllOfModeLeavesSameModeHomeTabWhenEmpty() {
        // SPEC-299：✕ 只关当前分段；该分段关空后补一个**同分段**主页标签，不跳段。
        BrowserTabManager.openNewTab(incognito = true, select = true)
        BrowserTabManager.closeAllOfMode(incognito = true)
        val left = BrowserTabManager.tabs.value
        assertEquals(2, left.size)
        assertTrue(left.any { !it.incognito && it.showHome })
        val incognitoHome = left.first { it.incognito }
        assertTrue(incognitoHome.showHome)
        assertTrue(incognitoHome.url.isNullOrBlank())
        assertEquals(incognitoHome.id, BrowserTabManager.activeTabId.value)
    }

    @Test
    fun openUrlWhenEmptyCreatesTab() {
        BrowserTabManager.openUrlInActive("https://example.com")
        assertEquals(1, BrowserTabManager.tabs.value.size)
        assertEquals("https://example.com", BrowserTabManager.tabs.value.first().url)
    }

    @Test
    fun tabCountIsExactPastNine() {
        // SPEC-234: reset(@Before) 后保底 1 个主页标签，再开 12 个共 13。
        repeat(12) { BrowserTabManager.openNewTab(select = false) }
        assertEquals(13, BrowserTabManager.tabs.value.size)
    }

    @Test
    fun closeAllOfModeKeepsOtherMode() {
        // SPEC-299：关闭常规分段不删除无痕标签；常规分段关空后补常规主页标签。
        BrowserTabManager.openNewTab(incognito = false, select = true)
        BrowserTabManager.openNewTab(incognito = false, select = false)
        val incognitoId = BrowserTabManager.openNewTab(incognito = true, select = false)
        BrowserTabManager.closeAllOfMode(incognito = false)
        val left = BrowserTabManager.tabs.value
        assertEquals(2, left.size)
        assertTrue(left.any { it.id == incognitoId })
        assertTrue(left.any { !it.incognito && it.showHome })
    }

    @Test
    fun openNewTabRespectsIncognitoFlag() {
        val id = BrowserTabManager.openNewTab(incognito = true, select = true)
        val tab = BrowserTabManager.tabs.value.first { it.id == id }
        assertTrue(tab.incognito)
    }

    @Test
    fun clearActiveToNtpKeepsUrlForTabRestore() {
        BrowserTabManager.openUrlInActive("https://example.com/path", omniboxLabel = "example")
        BrowserTabManager.updateActiveMeta("https://example.com/path", "Example Domain")
        assertTrue(BrowserTabManager.isWebSessionShowing(BrowserTabManager.activeTab()))
        BrowserTabManager.clearActiveToNtp()
        val parked = BrowserTabManager.activeTab()!!
        assertTrue(parked.showHome)
        assertEquals("https://example.com/path", parked.url)
        assertEquals("Example Domain", parked.title)
        // SPEC-267/274: showHome tab label comes from the UI-localized label (url/title kept for restore).
        assertEquals("New tab", BrowserTabManager.tabDisplayTitle(parked, "New tab"))
        // SPEC-097: parked NTP must not count as web session (main bottom bar).
        assertTrue(!BrowserTabManager.isWebSessionShowing(parked))
        // SPEC-100: release is deferred until exit animation; explicit call is safe.
        BrowserTabManager.releaseSessionHostIfParked()
        BrowserTabManager.switchTo(parked.id)
        val restored = BrowserTabManager.activeTab()!!
        assertTrue(!restored.showHome)
        assertEquals("https://example.com/path", restored.url)
        assertTrue(BrowserTabManager.isWebSessionShowing(restored))
    }

    @Test
    fun releaseSessionHostIfParkedSkippedWhenBackOnWeb() {
        BrowserTabManager.openUrlInActive("https://example.com/", omniboxLabel = "example")
        BrowserTabManager.clearActiveToNtp()
        assertTrue(BrowserTabManager.activeTab()!!.showHome)
        BrowserTabManager.switchTo(BrowserTabManager.activeTab()!!.id)
        assertTrue(!BrowserTabManager.activeTab()!!.showHome)
        // Must not destroy a live web session after user already left NTP.
        BrowserTabManager.releaseSessionHostIfParked()
        assertTrue(BrowserTabManager.isWebSessionShowing(BrowserTabManager.activeTab()))
    }

    @Test
    fun openUrlInActiveBumpsNavEpochClearHomeDoesNot() {
        BrowserTabManager.openUrlInActive("https://a.example/", omniboxLabel = "a")
        val e1 = BrowserTabManager.activeTab()!!.navEpoch
        assertTrue(e1 >= 1L)
        BrowserTabManager.clearActiveToNtp()
        assertEquals(e1, BrowserTabManager.activeTab()!!.navEpoch)
        BrowserTabManager.openUrlInActive("https://b.example/", omniboxLabel = "b")
        val after = BrowserTabManager.activeTab()!!
        assertEquals("https://b.example/", after.url)
        assertTrue(!after.showHome)
        assertEquals(e1 + 1L, after.navEpoch)
        // Idle label prefers host until real page title arrives.
        assertEquals("b.example", BrowserTabManager.tabDisplayTitle(after))
    }

    @Test
    fun switchToClearsShowHomeWithoutBumpingNavEpoch() {
        BrowserTabManager.openUrlInActive("https://a.example/")
        val e1 = BrowserTabManager.activeTab()!!.navEpoch
        BrowserTabManager.clearActiveToNtp()
        BrowserTabManager.switchTo(BrowserTabManager.activeTab()!!.id)
        val t = BrowserTabManager.activeTab()!!
        assertTrue(!t.showHome)
        assertEquals(e1, t.navEpoch)
        assertEquals("https://a.example/", t.url)
    }

    @Test
    fun pageDisplayLabelPrefersTitleThenHost() {
        assertEquals(
            "Example Domain",
            BrowserTabManager.pageDisplayLabel("Example Domain", "https://example.com/x"),
        )
        assertEquals(
            "example.com",
            BrowserTabManager.pageDisplayLabel(null, "https://www.example.com/x"),
        )
    }

    @Test
    fun updateActiveMetaIgnoresMismatchedSessionKey() {
        // SPEC-267: stale page callbacks must not clobber the newly active tab.
        BrowserTabManager.openUrlInActive("https://a.example/")
        val aId = BrowserTabManager.activeTabId.value
        BrowserTabManager.updateActiveMeta("https://a.example/", "A", sessionKey = aId)
        val bId = BrowserTabManager.openNewTab(url = "https://b.example/", select = true)
        BrowserTabManager.updateActiveMeta("https://a.example/stale", "STALE", sessionKey = aId)
        val b = BrowserTabManager.tabs.value.first { it.id == bId }
        assertEquals("https://b.example/", b.url)
        assertTrue(b.title != "STALE")
        BrowserTabManager.updateActiveMeta("https://b.example/ok", "B-OK", sessionKey = bId)
        assertEquals("https://b.example/ok", BrowserTabManager.activeTab()!!.url)
        assertEquals("B-OK", BrowserTabManager.activeTab()!!.title)
    }

    @Test
    fun openUserUrlFromWebCreatesNewTabAndKeepsOldPage() {
        BrowserTabManager.openUrlInActive("https://a.example/read")
        val oldId = BrowserTabManager.activeTabId.value
        BrowserTabManager.openUserUrl(
            "https://b.example/search",
            omniboxLabel = "搜索词",
        )
        assertEquals(2, BrowserTabManager.tabs.value.size)
        val old = BrowserTabManager.tabs.value.first { it.id == oldId }
        assertEquals("https://a.example/read", old.url)
        val active = BrowserTabManager.activeTab()!!
        assertEquals("https://b.example/search", active.url)
        assertEquals("搜索词", active.omniboxLabel)
    }

    @Test
    fun openUserUrlFromSoleBlankHomeReusesTab() {
        assertEquals(1, BrowserTabManager.tabs.value.size)
        BrowserTabManager.openUserUrl("https://one.example/", omniboxLabel = "one")
        assertEquals(1, BrowserTabManager.tabs.value.size)
        assertEquals("https://one.example/", BrowserTabManager.activeTab()!!.url)
    }

    @Test
    fun openUserUrlFromBlankHomeWithOtherTabsCreatesNewTab() {
        val homeId = BrowserTabManager.activeTabId.value
        BrowserTabManager.openNewTab(url = "https://other.example/", select = false)
        BrowserTabManager.openUserUrl("https://new.example/", omniboxLabel = "new")
        assertEquals(3, BrowserTabManager.tabs.value.size)
        assertTrue(BrowserTabManager.tabs.value.any { it.id == homeId })
        assertEquals("https://new.example/", BrowserTabManager.activeTab()!!.url)
    }

    @Test
    fun openUserUrlFromRestoredHomeWithUrlCreatesNewTab() {
        // SPEC-304：重启恢复后停在主页但仍保留旧网址，不属于「唯一空白主页」，必须新建。
        BrowserTabManager.openUrlInActive("https://a.example/read")
        val oldId = BrowserTabManager.activeTabId.value
        BrowserTabManager.clearActiveToNtp()
        assertTrue(BrowserTabManager.activeTab()!!.showHome)
        assertEquals("https://a.example/read", BrowserTabManager.activeTab()!!.url)

        BrowserTabManager.openUserUrl("https://b.example/", omniboxLabel = "b")

        assertEquals(2, BrowserTabManager.tabs.value.size)
        val old = BrowserTabManager.tabs.value.first { it.id == oldId }
        assertEquals("https://a.example/read", old.url)
        assertTrue(old.showHome)
        assertEquals("https://b.example/", BrowserTabManager.activeTab()!!.url)
        assertEquals("b", BrowserTabManager.activeTab()!!.omniboxLabel)
    }

    @Test
    fun restoreBothPagesAfterOpeningSecondPageFromHome() {
        val firstId = BrowserTabManager.openUserUrl("https://a.example/read")
        BrowserTabManager.updateActiveMeta("https://a.example/read", "Page A", sessionKey = firstId)
        BrowserTabManager.clearActiveToNtp()

        val secondId = BrowserTabManager.openUserUrl("https://b.example/search", omniboxLabel = "Query")
        assertEquals(2, BrowserTabManager.tabs.value.size)
        assertEquals("Query", BrowserTabManager.activeTab()!!.omniboxLabel)
        val first = BrowserTabManager.tabs.value.first { it.id == firstId }
        assertEquals("Page A", BrowserTabManager.tabGridTitle(first, "New tab"))

        BrowserTabManager.switchTo(firstId)
        assertEquals("https://a.example/read", BrowserTabManager.activeTab()!!.url)
        assertTrue(BrowserTabManager.isWebSessionShowing(BrowserTabManager.activeTab()))
        BrowserTabManager.switchTo(secondId)
        assertEquals("https://b.example/search", BrowserTabManager.activeTab()!!.url)
    }

    @Test
    fun resumeUserUrlSelectsSavedPageWithoutOverwritingCurrentPage() {
        val firstId = BrowserTabManager.openUserUrl("https://a.example/read")
        BrowserTabManager.clearActiveToNtp()
        val secondId = BrowserTabManager.openUserUrl("https://b.example/")

        BrowserTabManager.resumeUserUrl("https://a.example/read", "Page A")

        assertEquals(firstId, BrowserTabManager.activeTabId.value)
        assertTrue(BrowserTabManager.isWebSessionShowing(BrowserTabManager.activeTab()))
        assertEquals(2, BrowserTabManager.tabs.value.size)
        assertEquals("https://b.example/", BrowserTabManager.tabs.value.first { it.id == secondId }.url)
    }

    @Test
    fun resumeUserUrlDoesNotReplaceAnUnrelatedParkedPage() {
        val originalId = BrowserTabManager.openUserUrl("https://a.example/")
        BrowserTabManager.clearActiveToNtp()

        BrowserTabManager.resumeUserUrl("https://b.example/", "Page B")

        assertEquals(2, BrowserTabManager.tabs.value.size)
        assertEquals("https://a.example/", BrowserTabManager.tabs.value.first { it.id == originalId }.url)
        assertEquals("https://b.example/", BrowserTabManager.activeTab()!!.url)
    }

    @Test
    fun tabGridTitleUsesSavedPageEvenWhenHome() {
        val titled = BrowserTab(
            id = "titled",
            url = "https://example.com/a",
            title = "Example",
            incognito = false,
            showHome = true,
        )
        assertEquals("Example", BrowserTabManager.tabGridTitle(titled, "新标签页"))
        val untitled = titled.copy(title = "")
        assertEquals("example.com", BrowserTabManager.tabGridTitle(untitled, "新标签页"))
        val blank = titled.copy(url = null, title = "")
        assertEquals("新标签页", BrowserTabManager.tabGridTitle(blank, "新标签页"))
    }

    @Test
    fun lockedTabSurvivesCloseAllButCanBeClosedIndividually() {
        val keepId = BrowserTabManager.activeTabId.value
        BrowserTabManager.setTabLocked(keepId, true)
        BrowserTabManager.openNewTab(url = "https://close.example/", select = true)
        assertEquals(2, BrowserTabManager.tabs.value.size)
        assertTrue(BrowserTabManager.closeAll())
        assertEquals(1, BrowserTabManager.tabs.value.size)
        assertEquals(keepId, BrowserTabManager.activeTabId.value)
        // SPEC-282: lock only protects close-all; X still closes it.
        BrowserTabManager.close(keepId)
        assertEquals(1, BrowserTabManager.tabs.value.size)
        assertTrue(BrowserTabManager.tabs.value.first().showHome)
    }

    @Test
    fun closeAllReturnsFalseWhenEveryTabIsLocked() {
        val first = BrowserTabManager.activeTabId.value
        BrowserTabManager.setTabLocked(first, true)
        BrowserTabManager.openNewTab(url = "https://two.example/", select = false)
        val second = BrowserTabManager.tabs.value.last().id
        BrowserTabManager.setTabLocked(second, true)
        assertEquals(2, BrowserTabManager.tabs.value.size)
        assertTrue(!BrowserTabManager.closeAll())
        assertEquals(2, BrowserTabManager.tabs.value.size)
    }

    @Test
    fun closeAllOfModeSkipsLockedTabs() {
        val keepId = BrowserTabManager.activeTabId.value
        BrowserTabManager.setTabLocked(keepId, true)
        BrowserTabManager.openNewTab(url = "https://normal.example/", select = false)
        BrowserTabManager.openNewTab(incognito = true, select = false)
        BrowserTabManager.closeAllOfMode(incognito = false)
        val left = BrowserTabManager.tabs.value
        assertEquals(2, left.size)
        assertTrue(left.any { it.id == keepId })
        assertTrue(left.any { it.incognito })
    }

    @Test
    fun tabDisplayTitleOnHomeIsNewTab() {
        BrowserTabManager.openUrlInActive("https://example.com/", omniboxLabel = "ex")
        BrowserTabManager.updateActiveMeta("https://example.com/", "Example")
        BrowserTabManager.clearActiveToNtp()
        assertEquals("New tab", BrowserTabManager.tabDisplayTitle(BrowserTabManager.activeTab()!!, "New tab"))
    }
}
