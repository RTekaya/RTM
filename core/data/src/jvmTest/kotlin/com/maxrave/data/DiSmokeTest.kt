package com.maxrave.data

import com.maxrave.data.db.MusicDatabase
import com.maxrave.data.di.loader.loadAllModules
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.utils.Resource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform.getKoin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Milestone 5 acceptance (RECONSTRUCTION-ROADMAP.md): "startKoin { loadAllModules() } (with a
 * stub loadMediaService) resolves a repository and the DB with no missing bindings; a
 * HomeRepository.getHome() returns data."
 *
 * loadAllModules() registers every binding as `createdAtStart = true`, so startKoin {} +
 * loadAllModules() already IS the smoke test - any missing binding throws right there.
 */
class DiSmokeTest {
    @BeforeTest
    fun setUp() {
        startKoin {}
        loadAllModules()
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun koinResolvesDatabaseAndRepositoriesWithNoMissingBindings() {
        // getKoin().get<T>() throws if a binding is missing or its dependency graph doesn't
        // resolve - resolving it cleanly here, after startKoin{} + loadAllModules() already
        // eagerly built the whole createdAtStart=true graph, is itself the smoke test.
        val db: MusicDatabase = getKoin().get()
        val homeRepository: HomeRepository = getKoin().get()
        assertTrue(db::class.simpleName == "MusicDatabase_Impl")
        assertTrue(homeRepository::class.simpleName == "HomeRepositoryImpl")
    }

    @Test
    fun homeRepositoryGetHomeDataReturnsData() =
        runTest {
            val homeRepository = getKoin().get<HomeRepository>()
            val result = homeRepository.getHomeData(viewString = "View all", songString = "Song").first()
            assertIs<Resource.Success<Pair<String?, List<*>>>>(result)
            assertTrue(result.data?.second?.isNotEmpty() == true, "Expected getHomeData() to return at least one HomeItem")
        }
}
