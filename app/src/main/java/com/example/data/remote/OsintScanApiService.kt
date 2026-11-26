package com.example.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Url

/**
 * Retrofit service definition for the osintscan.app API and compatible JSON/SSE backends.
 * Defines dedicated endpoints with Retrofit @GET, @POST, @Query, @QueryMap, and @Url annotations
 * for user, domain, email, and phone lookups.
 */
interface OsintScanApiService {

    @GET("api/user/lookup")
    @Headers("Accept: application/json, text/event-stream")
    suspend fun lookupUser(
        @Query("username") username: String,
        @Query("includeMetadata") includeMetadata: Boolean = true
    ): Response<ResponseBody>

    @GET("api/domain/lookup")
    @Headers("Accept: application/json, text/event-stream")
    suspend fun lookupDomain(
        @Query("domain") domain: String,
        @Query("includeDns") includeDns: Boolean = true
    ): Response<ResponseBody>

    @GET("api/email/lookup")
    @Headers("Accept: application/json, text/event-stream")
    suspend fun lookupEmail(
        @Query("email") email: String
    ): Response<ResponseBody>

    @GET("api/phone/lookup")
    @Headers("Accept: application/json, text/event-stream")
    suspend fun lookupPhone(
        @Query("phone") phone: String
    ): Response<ResponseBody>

    @GET
    @Headers("Accept: application/json, text/event-stream")
    suspend fun lookupUserAtUrl(
        @Url url: String,
        @Query("username") username: String,
        @Query("includeMetadata") includeMetadata: Boolean = true
    ): Response<ResponseBody>

    @GET
    @Headers("Accept: application/json, text/event-stream")
    suspend fun lookupDomainAtUrl(
        @Url url: String,
        @Query("domain") domain: String,
        @Query("includeDns") includeDns: Boolean = true
    ): Response<ResponseBody>

    @GET
    suspend fun checkHealth(
        @Url healthUrl: String
    ): Response<ResponseBody>

    @GET
    @Headers("Accept: application/json, text/event-stream")
    suspend fun scanGet(
        @Url scanUrl: String,
        @QueryMap queryParams: Map<String, String>
    ): Response<ResponseBody>

    @POST
    @Headers(
        "Accept: application/json, text/event-stream",
        "Content-Type: application/json"
    )
    suspend fun scanPost(
        @Url scanUrl: String,
        @Body request: OsintScanRequestDto
    ): Response<ResponseBody>
}
