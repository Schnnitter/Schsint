package com.example

import com.example.core.engine.OsintScanBridgeStore
import com.example.core.model.FindingStatus
import com.example.core.model.TargetType
import com.example.data.remote.OsintScanApiService
import com.example.data.remote.OsintScanHeaderInterceptor
import com.example.data.repository.OsintScanApiRepository
import com.example.data.repository.OsintScanApiResult
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OsintScanRetrofitRepositoryTest {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private fun buildRepoWithMockTransport(
        token: String = "secret-test-token",
        handler: (Request) -> Response
    ): Pair<OsintScanApiRepository, MutableList<Request>> {
        val capturedRequests = mutableListOf<Request>()
        val mockTransport = Interceptor { chain ->
            val req = chain.request()
            capturedRequests.add(req)
            handler(req)
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(OsintScanHeaderInterceptor { token })
            .addInterceptor(mockTransport)
            .build()

        val service = Retrofit.Builder()
            .baseUrl("https://www.osintscan.app/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OsintScanApiService::class.java)

        return OsintScanApiRepository(service, moshi, OsintScanBridgeStore()) to capturedRequests
    }

    private fun syntheticResponse(
        req: Request,
        code: Int,
        contentType: String,
        body: String
    ): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("HTTP $code")
        .addHeader("Content-Type", contentType)
        .body(body.toResponseBody(contentType.toMediaType()))
        .build()

    @Test
    fun `header interceptor attaches User-Agent, Accept, Client-Version, and Bearer token`() = runTest {
        val (repo, requests) = buildRepoWithMockTransport(token = "my-api-token") { req ->
            syntheticResponse(
                req = req,
                code = 200,
                contentType = "application/json",
                body = """{"status":"ok","results":[{"site":"GitHub","url":"https://github.com/octocat","found":true,"category":"Dev"}]}"""
            )
        }

        val result = repo.executeScan("https://www.osintscan.app", "octocat", TargetType.USERNAME)
        assertTrue(result is OsintScanApiResult.Success)
        val success = result as OsintScanApiResult.Success
        assertEquals(1, success.data.size)
        assertEquals(FindingStatus.FOUND, success.data.first().status)
        assertEquals("GitHub", success.data.first().sourceName)

        val sent = requests.first()
        assertEquals("/api/user/lookup", sent.url.encodedPath)
        assertEquals("octocat", sent.url.queryParameter("username"))
        assertEquals("true", sent.url.queryParameter("includeMetadata"))
        assertEquals(OsintScanHeaderInterceptor.USER_AGENT, sent.header("User-Agent"))
        assertEquals(OsintScanHeaderInterceptor.CLIENT_VERSION, sent.header("X-Schsint-Client"))
        assertEquals("no-cache", sent.header("Cache-Control"))
        assertEquals("Bearer my-api-token", sent.header("Authorization"))
        assertTrue(sent.header("Accept")?.contains("application/json") == true)
    }

    @Test
    fun `domain lookup sends domain and includeDns query parameters`() = runTest {
        val (repo, requests) = buildRepoWithMockTransport { req ->
            syntheticResponse(
                req = req,
                code = 200,
                contentType = "application/json",
                body = """{"results":[{"site":"RDAP","url":"https://rdap.org/domain/example.org","found":true,"category":"Domain"}]}"""
            )
        }

        val result = repo.executeScan("https://www.osintscan.app", "example.org", TargetType.DOMAIN)
        assertTrue(result is OsintScanApiResult.Success)
        val sent = requests.first()
        assertEquals("/api/domain/lookup", sent.url.encodedPath)
        assertEquals("example.org", sent.url.queryParameter("domain"))
        assertEquals("true", sent.url.queryParameter("includeDns"))
    }

    @Test
    fun `repository parses SSE event-stream responses accurately`() = runTest {
        val ssePayload = """
            event: match
            data: {"site":"GitLab","url":"https://gitlab.com/octocat","found":true,"category":"Coding"}

            event: match
            data: {"site":"Reddit","url":"https://reddit.com/user/octocat","status":"not_found"}
        """.trimIndent()

        val (repo, _) = buildRepoWithMockTransport { req ->
            syntheticResponse(req, 200, "text/event-stream", ssePayload)
        }

        val result = repo.executeScan("https://custom.osintscan.local", "octocat", TargetType.USERNAME)
        assertTrue(result is OsintScanApiResult.Success)
        val findings = (result as OsintScanApiResult.Success).data
        assertEquals(2, findings.size)
        assertEquals(FindingStatus.FOUND, findings[0].status)
        assertEquals(FindingStatus.NOT_FOUND, findings[1].status)
    }

    @Test
    fun `repository handles HTML frontend, rate-limiting 429, auth 401, and timeouts cleanly`() = runTest {
        val (htmlRepo, _) = buildRepoWithMockTransport { req ->
            syntheticResponse(req, 200, "text/html", "<!DOCTYPE html><html><body>OSINTScan</body></html>")
        }
        val htmlRes = htmlRepo.executeScan("https://www.osintscan.app", "octocat", TargetType.USERNAME)
        assertTrue(htmlRes is OsintScanApiResult.HtmlFrontendOnly)

        val (rateRepo, _) = buildRepoWithMockTransport { req ->
            syntheticResponse(req, 429, "application/json", """{"error":"Rate limited"}""")
        }
        val rateRes = rateRepo.executeScan("https://www.osintscan.app", "octocat", TargetType.USERNAME)
        assertTrue(rateRes is OsintScanApiResult.HttpFailure)
        assertTrue((rateRes as OsintScanApiResult.HttpFailure).isRateLimited)

        val (authRepo, _) = buildRepoWithMockTransport { req ->
            syntheticResponse(req, 401, "application/json", """{"error":"Invalid token"}""")
        }
        val authRes = authRepo.executeScan("https://www.osintscan.app", "octocat", TargetType.USERNAME)
        assertTrue(authRes is OsintScanApiResult.HttpFailure)
        assertTrue((authRes as OsintScanApiResult.HttpFailure).isAuthError)

        val (timeoutRepo, _) = buildRepoWithMockTransport { _ ->
            throw SocketTimeoutException("Read timed out")
        }
        val timeoutRes = timeoutRepo.executeScan("https://www.osintscan.app", "octocat", TargetType.USERNAME)
        assertTrue(timeoutRes is OsintScanApiResult.TimeoutFailure)
    }
}
