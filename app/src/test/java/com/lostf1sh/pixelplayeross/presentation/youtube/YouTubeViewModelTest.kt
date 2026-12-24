package com.lostf1sh.pixelplayeross.presentation.youtube

import com.lostf1sh.pixelplayeross.MainCoroutineExtension
import com.lostf1sh.pixelplayeross.data.youtube.InnerTubeClient
import com.lostf1sh.pixelplayeross.data.HiddenMusic
import com.lostf1sh.pixelplayeross.data.youtube.YouTubeSearchCache
import com.lostf1sh.pixelplayeross.data.youtube.YtRef
import com.lostf1sh.pixelplayeross.data.youtube.YtArtist
import com.lostf1sh.pixelplayeross.data.youtube.YtArtistPage
import com.lostf1sh.pixelplayeross.data.youtube.YtSearchResult
import com.lostf1sh.pixelplayeross.data.youtube.YtSong
import com.lostf1sh.pixelplayeross.di.DispatcherProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainCoroutineExtension::class)
class YouTubeViewModelTest {
    private val innerTube = mockk<InnerTubeClient> { coEvery { searchSuggestions(any()) } returns emptyList() }
    private val dispatchers = mockk<DispatcherProvider> { every { default } answers { Dispatchers.Main } }

    private fun viewModel() = YouTubeViewModel(
        innerTube, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), dispatchers,
        YouTubeSearchCache(), mockk(relaxed = true) { every { hidden } returns MutableStateFlow(HiddenMusic()) },
    )

    private fun song(title: String) = YtSong("video_$title", title, listOf(YtRef("", "Artist")))

    @Test
    fun `a slow retry never replaces the results of a newer search`() = runTest {
        val slow = CompletableDeferred<YtSearchResult>()
        var oldSearches = 0
        coEvery { innerTube.search("old") } coAnswers { if (oldSearches++ == 0) throw IOException() else slow.await() }
        coEvery { innerTube.search("new") } returns YtSearchResult(songs = listOf(song("new")))
        val viewModel = viewModel()

        viewModel.onQueryChanged("old")
        advanceUntilIdle()
        assertEquals(true, viewModel.search.value.failed)
        viewModel.retrySearch()
        advanceUntilIdle()
        viewModel.onQueryChanged("new")
        advanceUntilIdle()
        slow.complete(YtSearchResult(songs = listOf(song("old"))))
        advanceUntilIdle()

        assertEquals("new", viewModel.settledQuery.value)
        assertEquals(listOf("new"), viewModel.search.value.data?.songs?.map { it.title })
    }

    @Test
    fun `playing a second row drops the first one that is still loading`() = runTest {
        val slow = CompletableDeferred<YtArtistPage>()
        fun page(title: String) = YtArtistPage(YtArtist(title, title, null), listOf(song(title)), emptyList(), emptyList())
        coEvery { innerTube.artist("a") } coAnswers { slow.await() }
        coEvery { innerTube.artist("b") } returns page("b")
        val viewModel = viewModel()
        val played = mutableListOf<String>()

        viewModel.loadArtistSongs("a") { songs -> played += songs.map { it.title } }
        advanceUntilIdle()
        viewModel.loadArtistSongs("b") { songs -> played += songs.map { it.title } }
        advanceUntilIdle()
        slow.complete(page("a"))
        advanceUntilIdle()

        assertEquals(listOf("b"), played)
    }

    @Test
    fun `searching the same again shows the results at once, without asking YouTube`() = runTest {
        listOf("one", "two").forEach { coEvery { innerTube.search(it) } returns YtSearchResult(songs = listOf(song(it))) }
        val viewModel = viewModel()
        listOf("one", "two").forEach { viewModel.onQueryChanged(it); advanceUntilIdle() }

        viewModel.onQueryChanged("one")

        assertEquals("one", viewModel.settledQuery.value)
        assertEquals(listOf("one"), viewModel.search.value.data?.songs?.map { it.title })
        advanceUntilIdle()
        coVerify(exactly = 1) { innerTube.search("one") }
    }

    @Test
    fun `an incomplete answer is searched for again`() = runTest {
        coEvery { innerTube.search(any()) } answers { YtSearchResult(songs = listOf(song(firstArg())), isComplete = false) }
        val viewModel = viewModel()

        listOf("one", "two", "one").forEach { viewModel.onQueryChanged(it); advanceUntilIdle() }

        coVerify(exactly = 2) { innerTube.search("one") }
    }
}
