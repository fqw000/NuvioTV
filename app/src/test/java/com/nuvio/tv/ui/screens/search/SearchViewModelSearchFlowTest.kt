package com.nuvio.tv.ui.screens.search

import android.content.Context
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.SearchHistoryDataStore
import com.nuvio.tv.data.local.WatchedSeriesStateHolder
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.CatalogRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import com.nuvio.tv.ui.components.posteroptions.PosterOptionsController
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val CATALOG_ID = "top"

/**
 * The search screen uses TVBox-style explicit search: typing only narrows the hint strip and
 * fetches smart-box suggestions, while the result search runs on submit (搜索 / title selection /
 * Enter), never per keystroke. These tests pin that flow down: typing must not search, dropping
 * below the minimum length retires a committed search, and submit is what populates the rows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelSearchFlowTest {

    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `typing a multi-character query does not run the search`() = runTest {
        val viewModel = newViewModel()

        viewModel.onEvent(SearchEvent.QueryChanged("wolf"))
        advanceUntilIdle()

        assertEquals("wolf", viewModel.uiState.value.query)
        assertEquals("", viewModel.uiState.value.submittedQuery)
        assertTrue(viewModel.uiState.value.catalogRows.isEmpty())
    }

    @Test
    fun `typing clears the smart suggestions until the fetch answers`() = runTest {
        val viewModel = newViewModel()

        viewModel.onEvent(SearchEvent.QueryChanged("wolf"))

        // Cleared on the keystroke, before the debounced fetch has run.
        assertEquals(emptyList<String>(), viewModel.uiState.value.smartSuggestions)

        // The mocked endpoint answers unsuccessfully, so nothing fills back in.
        advanceUntilIdle()
        assertEquals(emptyList<String>(), viewModel.uiState.value.smartSuggestions)
    }

    @Test
    fun `submitting runs the search and records the submitted query`() = runTest {
        val viewModel = newViewModel()

        viewModel.onEvent(SearchEvent.QueryChanged("wolf"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()

        assertEquals("wolf", viewModel.uiState.value.submittedQuery)
        assertTrue(viewModel.uiState.value.catalogRows.isNotEmpty())
    }

    @Test
    fun `submitting a query shorter than the minimum shows no results`() = runTest {
        val viewModel = newViewModel()

        viewModel.onEvent(SearchEvent.QueryChanged("w"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.submittedQuery)
        assertTrue(viewModel.uiState.value.catalogRows.isEmpty())
    }

    @Test
    fun `dropping below the minimum length retires the committed search`() = runTest {
        val viewModel = newViewModel()
        viewModel.onEvent(SearchEvent.QueryChanged("wolf"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()
        assertEquals("wolf", viewModel.uiState.value.submittedQuery)

        viewModel.onEvent(SearchEvent.QueryChanged("w"))
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.submittedQuery)
        assertTrue(viewModel.uiState.value.catalogRows.isEmpty())
    }

    @Test
    fun `clearing the field retires the committed search`() = runTest {
        val viewModel = newViewModel()
        viewModel.onEvent(SearchEvent.QueryChanged("wolf"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()
        assertEquals("wolf", viewModel.uiState.value.submittedQuery)

        viewModel.onEvent(SearchEvent.QueryChanged(""))
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.submittedQuery)
        assertTrue(viewModel.uiState.value.catalogRows.isEmpty())
    }

    @Test
    fun `typing after a commit keeps the results until a new submit`() = runTest {
        val viewModel = newViewModel()
        viewModel.onEvent(SearchEvent.QueryChanged("wolf"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()
        assertEquals("wolf", viewModel.uiState.value.submittedQuery)

        // Editing the field to another multi-character query must not tear down the committed
        // results and must not run a search.
        viewModel.onEvent(SearchEvent.QueryChanged("wolf of wall street"))
        advanceUntilIdle()

        assertEquals("wolf", viewModel.uiState.value.submittedQuery)
        assertTrue(viewModel.uiState.value.catalogRows.isNotEmpty())
    }

    private class SingleAddonRepository(private val addon: Addon) : AddonRepository {
        override fun getInstalledAddons(): Flow<List<Addon>> = flowOf(listOf(addon))
        override suspend fun fetchAddon(baseUrl: String): NetworkResult<Addon> = error("unused")
        override suspend fun addAddon(url: String) = error("unused")
        override suspend fun removeAddon(url: String) = error("unused")
        override suspend fun setAddonOrder(urls: List<String>) = error("unused")
        override suspend fun setAddonEnabled(url: String, enabled: Boolean) = error("unused")
    }

    /** Answers the submitted query with a single row named after it. */
    private class AnsweringCatalogRepository(private val addon: Addon) : CatalogRepository {
        override fun getCatalog(
            addonBaseUrl: String,
            addonId: String,
            addonName: String,
            catalogId: String,
            catalogName: String,
            type: String,
            skip: Int,
            skipStep: Int,
            extraArgs: Map<String, String>,
            supportsSkip: Boolean,
            posterScreen: com.nuvio.tv.core.poster.CustomPosterScreen
        ): Flow<NetworkResult<CatalogRow>> = flow {
            val query = extraArgs["search"].orEmpty()
            emit(NetworkResult.Loading)
            emit(
                NetworkResult.Success(
                    CatalogRow(
                        addonId = addon.id,
                        addonName = addon.displayName,
                        addonBaseUrl = addon.baseUrl,
                        catalogId = addon.catalogs.single().id,
                        catalogName = addon.catalogs.single().name,
                        type = ContentType.MOVIE,
                        items = listOf(
                            MetaPreview(
                                id = "id_$query",
                                type = ContentType.MOVIE,
                                name = query,
                                poster = null,
                                posterShape = PosterShape.POSTER,
                                background = null,
                                logo = null,
                                description = null,
                                releaseInfo = null,
                                imdbRating = null,
                                genres = emptyList()
                            )
                        )
                    )
                )
            )
        }
    }

    private fun newViewModel(): SearchViewModel {
        val addon = Addon(
            id = "addon",
            name = "Addon",
            version = "1",
            description = null,
            logo = null,
            baseUrl = "https://example.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = CATALOG_ID,
                    name = CATALOG_ID,
                    extra = listOf(CatalogExtra(name = "search"))
                )
            ),
            types = listOf(ContentType.MOVIE),
            resources = emptyList()
        )

        val layoutPreferences = mockk<LayoutPreferenceDataStore>()
        every { layoutPreferences.discoverLocation } returns flowOf(com.nuvio.tv.domain.model.DiscoverLocation.OFF)
        every { layoutPreferences.posterCardWidthDp } returns flowOf(126)
        every { layoutPreferences.posterLabelsEnabled } returns flowOf(true)
        every { layoutPreferences.catalogAddonNameEnabled } returns flowOf(true)
        every { layoutPreferences.posterCardHeightDp } returns flowOf(189)
        every { layoutPreferences.posterCardCornerRadiusDp } returns flowOf(12)
        every { layoutPreferences.catalogTypeSuffixEnabled } returns flowOf(true)
        every { layoutPreferences.hideUnreleasedContent } returns flowOf(false)

        val history = mockk<SearchHistoryDataStore>(relaxed = true)
        every { history.recentSearches } returns flowOf(emptyList())

        val watchProgress = mockk<WatchProgressRepository>()
        every { watchProgress.observeWatchedMovieIds() } returns flowOf(emptySet())

        val watchedSeries = mockk<WatchedSeriesStateHolder>()
        every { watchedSeries.fullyWatchedSeriesIds } returns MutableStateFlow(emptySet())

        return SearchViewModel(
            addonRepository = SingleAddonRepository(addon),
            catalogRepository = AnsweringCatalogRepository(addon),
            metaRepository = mockk(relaxed = true),
            discoverSelectionDataStore = mockk(relaxed = true),
            layoutPreferenceDataStore = layoutPreferences,
            searchHistoryDataStore = history,
            watchProgressRepository = watchProgress,
            watchedSeriesStateHolder = watchedSeries,
            posterOptions = mockk<PosterOptionsController>(relaxed = true),
            serverCatalog = mockk { every { searchAddons } returns flowOf(emptyList()) },
            okHttpClient = mockk<okhttp3.OkHttpClient>(relaxed = true),
            ioDispatcher = mainDispatcher,
            context = mockk<Context>(relaxed = true)
        )
    }
}
