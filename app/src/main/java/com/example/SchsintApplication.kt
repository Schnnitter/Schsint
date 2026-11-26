package com.example

import android.app.Application
import com.example.core.engine.CoreOsintEngine
import com.example.core.engine.OsintScanBridgeStore
import com.example.core.modules.BreachExposureModule
import com.example.core.modules.CrtShModule
import com.example.core.modules.DnsDohModule
import com.example.core.modules.GitHubProfileModule
import com.example.core.modules.GravatarEmailModule
import com.example.core.modules.MaigretModule
import com.example.core.modules.OsintModule
import com.example.core.modules.OsintScanAppModule
import com.example.core.modules.PhoneIntelModule
import com.example.core.modules.PublicIntelApisModule
import com.example.core.modules.RdapWhoisModule
import com.example.core.modules.SherlockModule
import com.example.core.modules.SignatureUsernameRunner
import com.example.core.modules.TlsHeadersModule
import com.example.core.modules.WhatsMyNameModule
import com.example.core.tools.BreachLookupService
import com.example.core.tools.NetworkReconService
import com.example.data.local.AppDatabase
import com.example.data.remote.OsintScanApiService
import com.example.data.remote.OsintScanHeaderInterceptor
import com.example.data.repository.OsintScanApiRepository
import com.example.data.repository.RulesetRepository
import com.example.data.repository.ScanRepository
import com.example.data.settings.SettingsDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class SchsintApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.build(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val osintScanBridgeStore: OsintScanBridgeStore by lazy { OsintScanBridgeStore() }

    @Volatile
    private var cachedOsintScanToken: String = ""

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val breachLookupService: BreachLookupService by lazy {
        BreachLookupService(okHttpClient)
    }

    val networkReconService: NetworkReconService by lazy {
        NetworkReconService(okHttpClient)
    }

    private val osintScanOkHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.HEADERS
            redactHeader("Authorization")
        }
        okHttpClient.newBuilder()
            .addInterceptor(OsintScanHeaderInterceptor { cachedOsintScanToken })
            .addInterceptor(logging)
            .build()
    }

    val osintScanApiService: OsintScanApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.osintscan.app/")
            .client(osintScanOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OsintScanApiService::class.java)
    }

    val osintScanApiRepository: OsintScanApiRepository by lazy {
        OsintScanApiRepository(
            apiService = osintScanApiService,
            moshi = moshi,
            bridgeStore = osintScanBridgeStore
        )
    }

    val rulesetRepository: RulesetRepository by lazy {
        RulesetRepository(database.schsintDao(), okHttpClient)
    }

    private val signatureRunner: SignatureUsernameRunner by lazy {
        SignatureUsernameRunner(okHttpClient)
    }

    val osintModules: List<OsintModule> by lazy {
        listOf(
            OsintScanAppModule(osintScanApiRepository, osintScanBridgeStore) {
                val s = settingsDataStore.getCurrentSettings()
                cachedOsintScanToken = s.osintScanApiToken
                s.osintScanEndpointUrl
            },
            WhatsMyNameModule(rulesetRepository, signatureRunner, okHttpClient),
            SherlockModule(rulesetRepository, signatureRunner, okHttpClient),
            MaigretModule(rulesetRepository, signatureRunner, okHttpClient),
            GitHubProfileModule(okHttpClient),
            PublicIntelApisModule(okHttpClient),
            GravatarEmailModule(okHttpClient),
            BreachExposureModule(okHttpClient),
            PhoneIntelModule(),
            DnsDohModule(okHttpClient),
            RdapWhoisModule(okHttpClient),
            TlsHeadersModule(okHttpClient),
            CrtShModule(okHttpClient)
        )
    }

    val coreEngine: CoreOsintEngine by lazy {
        CoreOsintEngine(osintModules, database.schsintDao())
    }

    val scanRepository: ScanRepository by lazy {
        ScanRepository(database.schsintDao(), coreEngine)
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            cachedOsintScanToken = settingsDataStore.getCurrentSettings().osintScanApiToken
            rulesetRepository.ensureBundledSeeded()
        }
        appScope.launch {
            settingsDataStore.settingsFlow.collect { s ->
                cachedOsintScanToken = s.osintScanApiToken
            }
        }
    }
}
