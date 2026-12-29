package com.hentaichan.app.data.remote.api

import com.hentaichan.app.data.remote.dto.GalleryItemDto
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

interface KhentaiApi {

    @GET("/")
    suspend fun fetchIndexHtml(): ResponseBody

    @GET("/ajax/search")
    suspend fun search(@QueryMap params: Map<String, String>): List<GalleryItemDto>

    @GET("/ajax/search-count")
    suspend fun searchCount(@QueryMap params: Map<String, String>): ResponseBody

    @GET("/ajax/search-tags")
    suspend fun searchTags(@Query("search") prefix: String): List<String>

    @GET("/r/{id}")
    suspend fun fetchReaderHtml(@Path("id") galleryId: Long): ResponseBody

    @GET("/js/data.js")
    suspend fun fetchTagDictionaryJs(): ResponseBody
}
