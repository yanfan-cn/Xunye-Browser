package io.legado.app.ui.book.info

import android.os.Bundle
import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.login.SourceLoginType
import io.legado.app.ui.main.MainActivity
import io.legado.app.utils.startActivity
import org.koin.androidx.viewmodel.ext.android.viewModel

class BookInfoActivity : BaseComposeActivity() {

    private val viewModel: BookInfoViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun Content() {
        BookInfoRouteScreen(
            bookUrl = intent.getStringExtra("bookUrl").orEmpty(),
            viewModel = viewModel,
            onBack = { finishAfterTransition() },
            onFinish = { resultCode, afterTransition ->
                resultCode?.let { setResult(it) }
                if (afterTransition) finishAfterTransition() else finish()
            },
            onOpenSearch = { keyword ->
                val url = io.legado.app.browser.engine.BrowserNtpPrefs(this).searchEngine()
                    .buildSearchUrl(keyword)
                io.legado.app.browser.engine.BrowserOpenBridge.offer(url)
                startActivity(MainActivity.createHomeIntent(this))
            },
            onOpenReader = { bookUrl, inBookshelf, chapterChanged ->
                startActivity(
                    MainActivity.createReadBookIntent(
                        context = this,
                        bookUrl = bookUrl,
                        inBookshelf = inBookshelf,
                        chapterChanged = chapterChanged,
                    )
                )
            },
            onOpenMangaReader = { bookUrl, inBookshelf, chapterChanged ->
                startActivity(
                    MainActivity.createReadMangaIntent(
                        context = this,
                        bookUrl = bookUrl,
                        inBookshelf = inBookshelf,
                        chapterChanged = chapterChanged,
                    )
                )
            },
            onNavigateToBookInfo = { name, author, bookUrl, origin, coverPath ->
                startActivity<BookInfoActivity> {
                    putExtra("bookUrl", bookUrl)
                    putExtra("name", name)
                    putExtra("author", author)
                    putExtra("origin", origin)
                    putExtra("coverPath", coverPath)
                }
            },
            onOpenCharacterDetail = { bookUrl, characterId ->
                startActivity(
                    MainActivity.createBookCharacterDetailIntent(
                        this,
                        bookUrl,
                        characterId
                    )
                )
            },
            onOpenCharacterNetwork = { bookUrl ->
                startActivity(MainActivity.createBookCharacterNetworkIntent(this, bookUrl))
            },
            onOpenCharacterList = { bookUrl ->
                startActivity(MainActivity.createBookCharacterListIntent(this, bookUrl))
            },
            onOpenKnowledgeList = { bookUrl ->
                startActivity(MainActivity.createBookKnowledgeListIntent(this, bookUrl))
            },
            onOpenEventList = { bookUrl ->
                startActivity(MainActivity.createBookEventListIntent(this, bookUrl))
            },
        )
    }

}
