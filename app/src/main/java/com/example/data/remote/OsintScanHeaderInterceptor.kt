package com.example.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Injects standard HTTP request headers required for OsintScan.app API / SSE negotiation
 * and optional user-configured Bearer authentication without exposing tokens in logs.
 */
class OsintScanHeaderInterceptor(
    private val tokenProvider: () -> String
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", USER_AGENT)
            .header("X-Schsint-Client", CLIENT_VERSION)
            .header("Cache-Control", "no-cache")

        if (original.header("Accept").isNullOrBlank()) {
            builder.header("Accept", DEFAULT_ACCEPT)
        }

        val token = tokenProvider().trim()
        if (token.isNotBlank() && original.header("Authorization").isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }

        return chain.proceed(builder.build())
    }

    companion object {
        const val USER_AGENT = "Schsint-OSINT-Android/2.0"
        const val CLIENT_VERSION = "Schsint-Android/2.0"
        const val DEFAULT_ACCEPT = "application/json, text/event-stream, text/html;q=0.8"
    }
}
