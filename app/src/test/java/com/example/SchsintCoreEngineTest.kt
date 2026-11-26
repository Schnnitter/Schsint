package com.example

import com.example.core.engine.InputValidator
import com.example.core.engine.NormalizerAndDeduplicator
import com.example.core.engine.ValidationResult
import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.ScanReportData
import com.example.core.model.ScanStatus
import com.example.core.model.ScanTaskSummary
import com.example.core.model.TargetType
import com.example.core.modules.BundledSignatures
import com.example.core.modules.SiteSignatureParser
import com.example.reports.HtmlReportGenerator
import com.example.reports.JsonReportGenerator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchsintCoreEngineTest {

    @Test
    fun `input validator auto-detects username, domain, and email`() {
        val user = InputValidator.validateAndResolve("@octo_cat", TargetType.AUTO)
        assertTrue(user is ValidationResult.Valid)
        assertEquals(TargetType.USERNAME, (user as ValidationResult.Valid).resolvedType)
        assertEquals("octo_cat", user.sanitizedTarget)

        val domain = InputValidator.validateAndResolve("https://Example.ORG/", TargetType.AUTO)
        assertTrue(domain is ValidationResult.Valid)
        assertEquals(TargetType.DOMAIN, (domain as ValidationResult.Valid).resolvedType)
        assertEquals("example.org", domain.sanitizedTarget)

        val email = InputValidator.validateAndResolve("Dev@Example.org", TargetType.AUTO)
        assertTrue(email is ValidationResult.Valid)
        assertEquals(TargetType.EMAIL, (email as ValidationResult.Valid).resolvedType)
        assertEquals("dev@example.org", email.sanitizedTarget)

        val phone = InputValidator.validateAndResolve("+1 (415) 555-2671", TargetType.AUTO)
        assertTrue(phone is ValidationResult.Valid)
        assertEquals(TargetType.PHONE, (phone as ValidationResult.Valid).resolvedType)
        assertEquals("+14155552671", phone.sanitizedTarget)

        val invalid = InputValidator.validateAndResolve("bad input with spaces", TargetType.AUTO)
        assertTrue(invalid is ValidationResult.Invalid)
    }

    @Test
    fun `osintscan bridge store ingests streamed json payloads`() {
        val store = com.example.core.engine.OsintScanBridgeStore()
        store.updateTarget("octocat")
        store.ingestStreamPayload("""{"site":"GitHub","url":"https://github.com/octocat","found":true,"category":"Dev"}""")
        val session = store.session.value
        assertEquals("octocat", session.activeTarget)
        assertEquals(1, session.capturedFindings.size)
        assertEquals("GitHub", session.capturedFindings.first().sourceName)
    }

    @Test
    fun `normalizer deduplicates canonical URLs across modules`() {
        val f1 = NormalizedFinding(
            id = "1",
            sourceName = "GitHub",
            category = "coding",
            url = "https://www.github.com/octocat/",
            moduleId = ModuleId.WHATSMYNAME,
            moduleName = "WhatsMyName Engine",
            status = FindingStatus.FOUND,
            retrievedAtEpochMs = 100L,
            latencyMs = 50L,
            confidenceLevel = ConfidenceLevel.MEDIUM,
            confidenceNote = "Matched"
        )
        val f2 = NormalizedFinding(
            id = "2",
            sourceName = "GitHub",
            category = "Developer",
            url = "https://github.com/octocat",
            moduleId = ModuleId.GITHUB_PROFILE,
            moduleName = "GitHub Public API",
            status = FindingStatus.FOUND,
            retrievedAtEpochMs = 200L,
            latencyMs = 40L,
            confidenceLevel = ConfidenceLevel.HIGH,
            confidenceNote = "API verified"
        )

        val outcome = NormalizerAndDeduplicator.normalizeAndDeduplicate(listOf(f1, f2))
        assertEquals(1, outcome.uniqueFindings.size)
        assertEquals(1, outcome.duplicates.size)
        assertEquals(ConfidenceLevel.HIGH, outcome.uniqueFindings.first().confidenceLevel)
        assertTrue(outcome.uniqueFindings.first().confidenceNote.contains("Corroborated by"))
    }

    @Test
    fun `bundled signature parsers load WhatsMyName, Sherlock, and Maigret schemas`() {
        val wmn = SiteSignatureParser.parseWhatsMyNameJson(BundledSignatures.whatsMyNameJson)
        val sherlock = SiteSignatureParser.parseSherlockJson(BundledSignatures.sherlockJson)
        val maigret = SiteSignatureParser.parseMaigretJson(BundledSignatures.maigretJson)

        assertTrue(wmn.size >= 20)
        assertTrue(sherlock.size >= 15)
        assertTrue(maigret.size >= 15)
    }

    @Test
    fun `html and json report generators include all 9 sections and escape xss`() {
        val report = ScanReportData(
            summary = ScanTaskSummary(
                scanId = "s-1",
                target = "octocat",
                targetType = TargetType.USERNAME,
                status = ScanStatus.PARTIAL,
                startedAtEpochMs = 1000L,
                completedAtEpochMs = 2500L,
                durationMs = 1500L,
                totalSourcesChecked = 40,
                matchesFound = 1,
                duplicateCount = 0,
                failedModulesCount = 1,
                reportVersion = "v1.0",
                cacheUsed = false
            ),
            findings = listOf(
                NormalizedFinding(
                    id = "f-1",
                    sourceName = "GitHub",
                    category = "Coding",
                    url = "https://github.com/octocat",
                    moduleId = ModuleId.GITHUB_PROFILE,
                    moduleName = "GitHub Public API",
                    status = FindingStatus.FOUND,
                    retrievedAtEpochMs = 1200L,
                    latencyMs = 90L,
                    confidenceLevel = ConfidenceLevel.HIGH,
                    confidenceNote = "Verified",
                    summary = "<script>alert(1)</script>"
                )
            ),
            duplicates = emptyList(),
            moduleExecutions = listOf(
                ModuleExecutionSummary(
                    moduleId = ModuleId.OSINTSCAN_APP,
                    moduleName = "OSINTScan.app Connector",
                    status = FindingStatus.UNAVAILABLE,
                    sourcesChecked = 3,
                    matchesFound = 0,
                    errorsCount = 1,
                    durationMs = 300L,
                    errorMessage = "No public API"
                )
            )
        )

        val html = HtmlReportGenerator.generate(report)
        assertTrue(html.contains("1. Overview"))
        assertTrue(html.contains("2. Scan Information"))
        assertTrue(html.contains("3. Sources Checked"))
        assertTrue(html.contains("4. Public Profile Matches"))
        assertTrue(html.contains("5. Source Links"))
        assertTrue(html.contains("6. Duplicate Results"))
        assertTrue(html.contains("7. Failed &amp; Unavailable Modules"))
        assertTrue(html.contains("8. Confidence and Limitations"))
        assertTrue(html.contains("9. Technical Summary"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))

        val json = JsonReportGenerator.generate(report)
        assertTrue(json.contains("\"product\": \"Schsint\""))
        assertTrue(json.contains("\"reportVersion\": \"v1.0\""))
    }

    @Test
    fun `osint toolkit builds google dorks, hashes, and e164 metadata`() {
        val dorks = com.example.core.tools.OsintToolkit.buildGoogleDorks("octocat")
        assertTrue(dorks.any { it.category == com.example.core.tools.DorkCategory.CONTACT_PHONE })
        assertTrue(dorks.any { it.query.contains("\"octocat\"") && it.query.contains("phone") })
        assertTrue(dorks.all { it.googleSearchUrl.startsWith("https://www.google.com/search?q=") })

        val hashes = com.example.core.tools.OsintToolkit.computeHashes("dev@example.org")
        assertEquals(32, hashes.md5.length)
        assertEquals(64, hashes.sha256.length)
        assertTrue(hashes.gravatarJsonUrl.endsWith(".json"))

        val phone = com.example.core.tools.OsintToolkit.parsePhoneMetadata("+1 (415) 555-2671")
        assertEquals("+14155552671", phone?.normalizedE164)
        assertEquals("+1", phone?.countryCode)
    }

    @Test
    fun `breach lookup service parses xposedornot and hibp public catalog json`() = kotlinx.coroutines.test.runTest {
        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val body = when {
                    url.contains("breach-analytics") -> """
                        {"ExposedBreaches":{"breaches_details":[{"breach":"DemoBreach","domain":"example.org","xposed_date":"2022-05-01","xposed_records":1200,"xposed_data":"Email addresses; Usernames; Phone numbers","details":"Public sample disclosure."}]}}
                    """.trimIndent()
                    url.contains("haveibeenpwned.com/api/v3/breaches") -> """
                        [{"Name":"CatalogEvent","Title":"Catalog Event","Domain":"example.org","BreachDate":"2023-02-10","PwnCount":5000,"DataClasses":["Email addresses","Phone numbers"],"Description":"Public catalog entry."}]
                    """.trimIndent()
                    else -> "{}"
                }
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val service = com.example.core.tools.BreachLookupService(client)
        val result = service.lookupEmailOrDomain("user@example.org")
        assertEquals(2, result.records.size)
        assertTrue(result.records.any { it.name == "DemoBreach" && it.dataClasses.contains("Phone numbers") })
        assertTrue(result.records.any { it.name == "Catalog Event" && it.sourceCatalog == "HIBP Public Catalog" })
    }

    @Test
    fun `pdf exporter formats search results and live progress into valid pdf bytes`() {
        val findings = (1..18).map { i ->
            NormalizedFinding(
                id = "f-$i",
                sourceName = "Source Platform $i",
                category = "Developer",
                url = "https://example.org/very/long/path/without/spaces/for/wrapping/check/$i/profile/octocat_verified_identifier",
                moduleId = ModuleId.GITHUB_PROFILE,
                moduleName = "GitHub Public API",
                status = FindingStatus.FOUND,
                retrievedAtEpochMs = 1500L + i,
                latencyMs = 45L + i,
                confidenceLevel = ConfidenceLevel.HIGH,
                confidenceNote = "Verified public JSON endpoint",
                summary = "Public handle verified with metadata summary #$i",
                httpStatus = 200
            )
        }
        val report = ScanReportData(
            summary = ScanTaskSummary(
                scanId = "pdf-test-1",
                target = "octocat",
                targetType = TargetType.USERNAME,
                status = ScanStatus.COMPLETED,
                startedAtEpochMs = 1700000000000L,
                completedAtEpochMs = 1700000001500L,
                durationMs = 1500L,
                totalSourcesChecked = 45,
                matchesFound = findings.size,
                duplicateCount = 1,
                failedModulesCount = 0,
                reportVersion = "v1.2",
                cacheUsed = false
            ),
            findings = findings,
            duplicates = listOf(
                com.example.core.model.DuplicateFinding(
                    canonicalUrl = "https://github.com/octocat",
                    sourceName = "GitHub",
                    primaryModuleName = "API",
                    duplicateModuleName = "Signature",
                    originalUrl = "https://github.com/octocat",
                    detectedAtEpochMs = 1700000001000L
                )
            ),
            moduleExecutions = listOf(
                ModuleExecutionSummary(
                    moduleId = ModuleId.GITHUB_PROFILE,
                    moduleName = "GitHub Public API",
                    status = FindingStatus.FOUND,
                    sourcesChecked = 2,
                    matchesFound = 1,
                    errorsCount = 0,
                    durationMs = 120L
                )
            )
        )

        val out = java.io.ByteArrayOutputStream()
        com.example.reports.PdfReportExporter.formatSearchResultsToPdf(report, out)
        val bytes = out.toByteArray()
        val pdfText = bytes.decodeToString()
        assertTrue(bytes.size > 1000)
        assertEquals("%PDF-", bytes.decodeToString(0, 5))
        assertTrue(pdfText.contains("%%EOF"))
        assertTrue(pdfText.contains("SCHSINT OSINT REPORT"))
        assertTrue(pdfText.contains("Source Platform 1"))

        val liveOut = java.io.ByteArrayOutputStream()
        val progress = com.example.core.model.ScanProgress(
            isRunning = false,
            scanId = "live-1",
            target = "octocat",
            resolvedTargetType = TargetType.USERNAME,
            processedSources = 18,
            totalEstimatedSources = 18,
            matchesFound = findings.size,
            liveFindings = findings
        )
        com.example.reports.PdfReportExporter.formatCurrentResultsToPdf(progress, liveOut)
        val liveBytes = liveOut.toByteArray()
        assertTrue(liveBytes.size > 1000)
        assertEquals("%PDF-", liveBytes.decodeToString(0, 5))
        assertTrue(liveBytes.decodeToString().contains("%%EOF"))

        val paint = android.graphics.Paint().apply { textSize = 9f }
        val wrapped = com.example.reports.PdfReportExporter.wrapText(
            "https://example.org/unbreakable/super/long/url/that/exceeds/width/completely",
            paint,
            120f
        )
        assertTrue(wrapped.size >= 2)
        assertTrue(wrapped.all { paint.measureText(it) <= 120.5f })
    }

    @Test
    fun `network recon service verifies k-anonymity password range and domain dns spf dmarc`() = kotlinx.coroutines.test.runTest {
        // SHA-1("password") = 5BAA61E4C9B93F3F0682250B6CF8331B7EE68FD8
        var requestedUrl = ""
        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrl = url
                val body = when {
                    url.contains("api.pwnedpasswords.com/range/5BAA6") ->
                        "00000000000000000000000000000000000:1\n1E4C9B93F3F0682250B6CF8331B7EE68FD8:987654\n"
                    url.contains("cloudflare-dns.com") && url.contains("type=A") ->
                        """{"Answer":[{"data":"93.184.216.34"}]}"""
                    url.contains("cloudflare-dns.com") && url.contains("_dmarc.example.org") ->
                        """{"Answer":[{"data":"\"v=DMARC1; p=reject; rua=mailto:dmarc@example.org\""}]}"""
                    url.contains("cloudflare-dns.com") && url.contains("type=TXT") ->
                        """{"Answer":[{"data":"\"v=spf1 -all\""}]}"""
                    url.contains("crt.sh") ->
                        """[{"name_value":"www.example.org\napi.example.org"}]"""
                    url.contains("ipwho.is") ->
                        """{"success":true,"city":"Los Angeles","country":"United States","connection":{"asn":15133,"org":"Edgecast"}}"""
                    else -> "{}"
                }
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val service = com.example.core.tools.NetworkReconService(client)
        val pwResult = service.checkPasswordKAnonymity("password")
        assertTrue(requestedUrl.endsWith("/range/5BAA6"))
        assertFalse(requestedUrl.contains("1E4C9"))
        assertTrue(pwResult.isPwned)
        assertEquals(987654L, pwResult.exposureCount)

        val domainRecon = service.inspectTarget("example.org")
        assertEquals("Domain", domainRecon.targetKind)
        assertTrue(domainRecon.spfStatus?.contains("v=spf1") == true)
        assertTrue(domainRecon.dmarcStatus?.contains("reject") == true)
        assertTrue(domainRecon.ctSubdomains.contains("api.example.org"))
        assertTrue(domainRecon.asnInfo?.contains("AS15133") == true)
    }
}
