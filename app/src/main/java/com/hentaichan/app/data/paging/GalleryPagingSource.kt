package com.hentaichan.app.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.hentaichan.app.data.remote.adapter.CatalogClient
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.SearchParams
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.search.HybridSearchPlan

data class GalleryCursorKey(
    val nextId: Long? = null,
    val nextViews: Long? = null,
    val nextViewsId: Long? = null,
    val nextIndex: Long? = null,
    val isInitial: Boolean = true,
)

class GalleryPagingSource(
    private val catalogClient: CatalogClient,
    private val baseParams: SearchParams,
    private val hybridPlan: HybridSearchPlan,
) : PagingSource<GalleryCursorKey, Gallery>() {

    override fun getRefreshKey(state: PagingState<GalleryCursorKey, Gallery>): GalleryCursorKey? = null

    override suspend fun load(params: LoadParams<GalleryCursorKey>): LoadResult<GalleryCursorKey, Gallery> {
        val cursor = params.key ?: GalleryCursorKey(isInitial = true)
        return try {
            val serverConfig = catalogClient.getServerConfig()
            val requestParams = baseParams.copy(
                search = hybridPlan.serverSearchQuery,
                nextId = cursor.nextId,
                nextViews = cursor.nextViews,
                nextViewsId = cursor.nextViewsId,
                nextIndex = cursor.nextIndex,
                offset = if (cursor.isInitial) baseParams.offset else null,
            )

            val rawItems = catalogClient.search(requestParams)
            val nextKey = computeNextKey(
                rawItems = rawItems,
                searchLimit = serverConfig.searchLimit,
                sort = baseParams.sort,
                isFavSearch = isFavSearch(hybridPlan.serverSearchQuery),
            )
            val visibleItems = rawItems.filter { hybridPlan.shouldKeep(it) }

            LoadResult.Page(
                data = visibleItems,
                prevKey = null,
                nextKey = nextKey,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    private fun computeNextKey(
        rawItems: List<Gallery>,
        searchLimit: Int,
        sort: SearchSort?,
        isFavSearch: Boolean,
    ): GalleryCursorKey? {
        if (rawItems.size < searchLimit) return null
        if (sort == SearchSort.RANDOM) return null
        val lastRawItem = rawItems.lastOrNull() ?: return null

        return when {
            sort == SearchSort.POPULAR -> GalleryCursorKey(
                nextViews = lastRawItem.views,
                nextViewsId = lastRawItem.id,
                isInitial = false,
            )
            sort == SearchSort.FAV_DESC || sort == SearchSort.FAV_ASC || (sort == null && isFavSearch) -> {
                val nextIdx = lastRawItem.favoriteIndex ?: return null
                GalleryCursorKey(
                    nextIndex = nextIdx,
                    isInitial = false,
                )
            }
            else -> GalleryCursorKey(
                nextId = lastRawItem.id,
                isInitial = false,
            )
        }
    }

    private fun isFavSearch(query: String): Boolean {
        return Regex("""(^| )fav:[0-9]+($| )""").containsMatchIn(query)
    }
}
