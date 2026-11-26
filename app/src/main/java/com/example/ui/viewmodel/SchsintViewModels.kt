package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.SchsintApplication
import com.example.core.engine.CoreOsintEngine
import com.example.core.engine.InputValidator
import com.example.core.engine.ValidationResult
import com.example.core.model.AppSettings
import com.example.core.model.ExportFormat
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.ScanProgress
import com.example.core.model.ScanReportData
import com.example.core.model.ScanTaskSummary
import com.example.core.model.TargetType
import com.example.core.tools.BreachAuditResult
import com.example.core.tools.BreachLookupService
import com.example.core.tools.DorkCategory
import com.example.core.tools.GoogleDorkQuery
import com.example.core.tools.HashToolkitResult
import com.example.core.tools.NetworkReconResult
import com.example.core.tools.NetworkReconService
import com.example.core.tools.OsintToolkit
import com.example.core.tools.PasswordAuditResult
import com.example.core.tools.PhoneMetadataResult
import com.example.data.local.ModuleRulesetEntity
import com.example.data.repository.RulesetRepository
import com.example.data.repository.RulesetUpdateOutcome
import com.example.data.repository.ScanRepository
import com.example.data.settings.SettingsDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanUiState(
    val targetInput: String = "",
    val selectedTargetType: TargetType = TargetType.AUTO,
    val detectedTargetType: TargetType? = null,
    val authorizedConfirmed: Boolean = false,
    val bypassCache: Boolean = false,
    val validationError: String? = null,
    val completedScanId: String? = null
)

class ScanViewModel(
    private val engine: CoreOsintEngine,
    private val settingsDataStore: SettingsDataStore,
    private val scanRepository: ScanRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    val scanProgress: StateFlow<ScanProgress> = engine.progress

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    val recentScans: StateFlow<List<ScanTaskSummary>> = scanRepository.scanHistoryFlow
        .map { it.take(4) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activeScanJob: Job? = null

    fun onTargetChanged(value: String) {
        val detected = when (val res = InputValidator.validateAndResolve(value, _uiState.value.selectedTargetType)) {
            is ValidationResult.Valid -> res.resolvedType
            is ValidationResult.Invalid -> null
        }
        _uiState.update {
            it.copy(
                targetInput = value,
                detectedTargetType = detected,
                validationError = null
            )
        }
    }

    fun onTargetTypeSelected(type: TargetType) {
        val detected = when (val res = InputValidator.validateAndResolve(_uiState.value.targetInput, type)) {
            is ValidationResult.Valid -> res.resolvedType
            is ValidationResult.Invalid -> null
        }
        _uiState.update {
            it.copy(
                selectedTargetType = type,
                detectedTargetType = detected,
                validationError = null
            )
        }
    }

    fun onAuthorizationToggled(confirmed: Boolean) {
        _uiState.update { it.copy(authorizedConfirmed = confirmed, validationError = null) }
    }

    fun onBypassCacheToggled(bypass: Boolean) {
        _uiState.update { it.copy(bypassCache = bypass) }
    }

    fun startScan() {
        val state = _uiState.value
        if (!state.authorizedConfirmed) {
            _uiState.update {
                it.copy(validationError = "Confirm authorization before starting a public check.")
            }
            return
        }

        activeScanJob?.cancel()
        _uiState.update { it.copy(validationError = null, completedScanId = null) }

        activeScanJob = viewModelScope.launch {
            try {
                val currentSettings = settingsDataStore.getCurrentSettings()
                val result = engine.runScan(
                    rawTarget = state.targetInput,
                    requestedType = state.selectedTargetType,
                    selectedModuleIds = ModuleId.entries.toSet(),
                    settings = currentSettings,
                    bypassCache = state.bypassCache
                )
                result.onSuccess { report ->
                    _uiState.update { it.copy(completedScanId = report.summary.scanId) }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(validationError = err.message ?: "Scan failed to start.")
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(validationError = "Scan cancelled by user.") }
            }
        }
    }

    fun cancelScan() {
        activeScanJob?.cancel()
        activeScanJob = null
    }

    fun consumeCompletedScanId() {
        _uiState.update { it.copy(completedScanId = null) }
    }

    suspend fun getPersistedReport(scanId: String?): ScanReportData? {
        if (scanId.isNullOrBlank()) return null
        return scanRepository.observeReport(scanId).firstOrNull()
    }
}

enum class ToolSection(val label: String) {
    DORKS("Dorks"),
    BREACHES("Breaches"),
    NET_RECON("Net / IP"),
    UTILITIES("Utilities")
}

data class ToolsUiState(
    val activeSection: ToolSection = ToolSection.DORKS,
    val dorkTarget: String = "",
    val selectedCategory: DorkCategory = DorkCategory.ALL,
    val customDorkQuery: String = "",
    val dorkQueries: List<GoogleDorkQuery> = emptyList(),
    val breachInput: String = "",
    val breachAuthorized: Boolean = false,
    val isCheckingBreaches: Boolean = false,
    val breachResult: BreachAuditResult? = null,
    val breachError: String? = null,
    val passwordInput: String = "",
    val isCheckingPassword: Boolean = false,
    val passwordAuditResult: PasswordAuditResult? = null,
    val passwordAuditError: String? = null,
    val netInput: String = "",
    val isRunningNetRecon: Boolean = false,
    val netReconResult: NetworkReconResult? = null,
    val netReconError: String? = null,
    val hashInput: String = "",
    val hashResult: HashToolkitResult? = null,
    val phoneInput: String = "",
    val phoneResult: PhoneMetadataResult? = null
)

class ToolsViewModel(
    private val breachLookupService: BreachLookupService,
    private val networkReconService: NetworkReconService
) : ViewModel() {

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    fun selectSection(section: ToolSection) {
        _uiState.update { it.copy(activeSection = section) }
    }

    fun prefillTarget(target: String, section: ToolSection = ToolSection.DORKS) {
        val clean = target.trim()
        val queries = OsintToolkit.buildGoogleDorks(clean, _uiState.value.selectedCategory)
        _uiState.update {
            it.copy(
                activeSection = section,
                dorkTarget = clean,
                dorkQueries = queries,
                customDorkQuery = queries.firstOrNull()?.query ?: "\"$clean\"",
                breachInput = if (clean.contains("@") || clean.contains(".")) clean else it.breachInput,
                netInput = if (clean.contains(".") || networkReconService.isIpAddress(clean)) clean else it.netInput,
                phoneInput = if (clean.startsWith("+")) clean else it.phoneInput,
                phoneResult = if (clean.startsWith("+")) OsintToolkit.parsePhoneMetadata(clean) else it.phoneResult
            )
        }
    }

    fun onDorkTargetChanged(value: String) {
        val category = _uiState.value.selectedCategory
        val queries = OsintToolkit.buildGoogleDorks(value, category)
        _uiState.update {
            it.copy(
                dorkTarget = value,
                dorkQueries = queries,
                customDorkQuery = queries.firstOrNull()?.query ?: if (value.isBlank()) "" else "\"${value.trim()}\""
            )
        }
    }

    fun onDorkCategorySelected(category: DorkCategory) {
        val target = _uiState.value.dorkTarget
        val queries = OsintToolkit.buildGoogleDorks(target, category)
        _uiState.update {
            it.copy(
                selectedCategory = category,
                dorkQueries = queries
            )
        }
    }

    fun onCustomDorkChanged(query: String) {
        _uiState.update { it.copy(customDorkQuery = query) }
    }

    fun onBreachInputChanged(value: String) {
        _uiState.update { it.copy(breachInput = value, breachError = null) }
    }

    fun onBreachAuthorizedToggled(confirmed: Boolean) {
        _uiState.update { it.copy(breachAuthorized = confirmed, breachError = null) }
    }

    fun runBreachLookup() {
        val state = _uiState.value
        val target = state.breachInput.trim()
        if (target.isBlank() || (!target.contains("@") && !target.contains("."))) {
            _uiState.update {
                it.copy(breachError = "Enter a valid email address or domain (e.g. name@example.org or example.org).")
            }
            return
        }
        if (!state.breachAuthorized) {
            _uiState.update {
                it.copy(breachError = "Confirm authorization before checking public breach catalogs.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingBreaches = true, breachError = null) }
            try {
                val res = breachLookupService.lookupEmailOrDomain(target)
                _uiState.update {
                    it.copy(isCheckingBreaches = false, breachResult = res)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCheckingBreaches = false,
                        breachError = e.message ?: "Unable to reach public breach catalogs."
                    )
                }
            }
        }
    }

    fun onPasswordInputChanged(value: String) {
        _uiState.update { it.copy(passwordInput = value, passwordAuditError = null) }
    }

    fun runPasswordAudit() {
        val pw = _uiState.value.passwordInput
        if (pw.isEmpty()) {
            _uiState.update { it.copy(passwordAuditError = "Enter a passphrase to check against k-Anonymity dumps.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingPassword = true, passwordAuditError = null) }
            try {
                val res = networkReconService.checkPasswordKAnonymity(pw)
                _uiState.update { it.copy(isCheckingPassword = false, passwordAuditResult = res) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCheckingPassword = false,
                        passwordAuditError = e.message ?: "Unable to query password range API."
                    )
                }
            }
        }
    }

    fun onNetInputChanged(value: String) {
        _uiState.update { it.copy(netInput = value, netReconError = null) }
    }

    fun runNetworkRecon() {
        val target = _uiState.value.netInput.trim()
        if (target.isBlank() || (!target.contains(".") && !networkReconService.isIpAddress(target))) {
            _uiState.update {
                it.copy(netReconError = "Enter a valid domain (example.org) or IPv4/IPv6 address.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningNetRecon = true, netReconError = null) }
            try {
                val res = networkReconService.inspectTarget(target)
                _uiState.update { it.copy(isRunningNetRecon = false, netReconResult = res) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningNetRecon = false,
                        netReconError = e.message ?: "Network inspection failed."
                    )
                }
            }
        }
    }

    fun onHashInputChanged(value: String) {
        _uiState.update {
            it.copy(
                hashInput = value,
                hashResult = if (value.isNotBlank()) OsintToolkit.computeHashes(value) else null
            )
        }
    }

    fun onPhoneInputChanged(value: String) {
        _uiState.update {
            it.copy(
                phoneInput = value,
                phoneResult = OsintToolkit.parsePhoneMetadata(value)
            )
        }
    }
}

data class ModulesUiState(
    val isCheckingHealth: Boolean = false,
    val syncingModuleId: ModuleId? = null,
    val healthResults: Map<ModuleId, ModuleHealthStatus> = emptyMap(),
    val rulesets: Map<String, ModuleRulesetEntity> = emptyMap(),
    val statusBanner: String? = null
)

class ModulesViewModel(
    private val scanRepository: ScanRepository,
    private val rulesetRepository: RulesetRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModulesUiState())
    val uiState: StateFlow<ModulesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            rulesetRepository.rulesetsFlow.collect { list ->
                _uiState.update { state ->
                    state.copy(rulesets = list.associateBy { it.moduleId })
                }
            }
        }
        runHealthChecks()
    }

    fun runHealthChecks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingHealth = true, statusBanner = null) }
            val results = scanRepository.checkAllModulesHealth()
            _uiState.update {
                it.copy(
                    isCheckingHealth = false,
                    healthResults = results.associateBy { h -> h.moduleId },
                    statusBanner = "Verified ${results.count { h -> h.isAvailable }}/${results.size} modules reachable."
                )
            }
        }
    }

    fun syncRuleset(moduleId: ModuleId) {
        viewModelScope.launch {
            _uiState.update { it.copy(syncingModuleId = moduleId, statusBanner = null) }
            val outcome: RulesetUpdateOutcome = rulesetRepository.syncModuleFromUpstream(moduleId)
            _uiState.update {
                it.copy(
                    syncingModuleId = null,
                    statusBanner = outcome.message
                )
            }
            if (outcome.success) {
                runHealthChecks()
            }
        }
    }

    fun syncAllSignatureDatabases() {
        viewModelScope.launch {
            val targets = listOf(ModuleId.WHATSMYNAME, ModuleId.SHERLOCK, ModuleId.MAIGRET)
            val messages = mutableListOf<String>()
            for (id in targets) {
                _uiState.update { it.copy(syncingModuleId = id) }
                val res = rulesetRepository.syncModuleFromUpstream(id)
                messages.add("${id.displayName}: ${if (res.success) "${res.rulesCount} rules" else res.message}")
            }
            _uiState.update {
                it.copy(syncingModuleId = null, statusBanner = messages.joinToString(" • "))
            }
            runHealthChecks()
        }
    }
}

class HistoryViewModel(
    private val scanRepository: ScanRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val historyItems: StateFlow<List<ScanTaskSummary>> = combine(
        scanRepository.scanHistoryFlow,
        _searchQuery
    ) { items, query ->
        if (query.isBlank()) items
        else items.filter {
            it.target.contains(query, ignoreCase = true) ||
                it.targetType.displayName.contains(query, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun deleteScan(scanId: String) {
        viewModelScope.launch {
            scanRepository.deleteScan(scanId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            scanRepository.clearAllHistory()
        }
    }
}

class ReportViewModel(
    private val scanId: String,
    private val scanRepository: ScanRepository
) : ViewModel() {

    val reportState: StateFlow<ScanReportData?> = scanRepository.observeReport(scanId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun bumpReportVersion() {
        val current = reportState.value?.summary?.reportVersion ?: return
        viewModelScope.launch {
            scanRepository.bumpReportVersion(scanId, current)
        }
    }
}

class SettingsViewModel(
    private val settingsDataStore: SettingsDataStore,
    private val scanRepository: ScanRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val cacheCount: StateFlow<Int> = scanRepository.cacheCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun updateConcurrency(value: Int) = update { it.copy(maxConcurrency = value) }
    fun updateTimeout(seconds: Int) = update { it.copy(requestTimeoutSeconds = seconds) }
    fun updateRateLimit(ms: Long) = update { it.copy(rateLimitDelayMs = ms) }
    fun updateMaxSources(limit: Int) = update { it.copy(maxSourcesPerScan = limit) }
    fun updateCacheEnabled(enabled: Boolean) = update { it.copy(cacheEnabled = enabled) }
    fun updateCacheTtl(minutes: Int) = update { it.copy(cacheTtlMinutes = minutes) }
    fun updateOsintScanEndpoint(url: String) = update { it.copy(osintScanEndpointUrl = url) }
    fun updateOsintScanToken(token: String) = update { it.copy(osintScanApiToken = token) }
    fun updateDefaultExportFormat(format: ExportFormat) = update { it.copy(defaultExportFormat = format) }

    fun clearCache() {
        viewModelScope.launch {
            scanRepository.clearCache()
        }
    }

    private fun update(block: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsDataStore.updateSettings(block)
        }
    }
}

class SchsintViewModelFactory(
    private val app: SchsintApplication,
    private val scanId: String? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ScanViewModel::class.java) ->
                ScanViewModel(app.coreEngine, app.settingsDataStore, app.scanRepository) as T
            modelClass.isAssignableFrom(ToolsViewModel::class.java) ->
                ToolsViewModel(app.breachLookupService, app.networkReconService) as T
            modelClass.isAssignableFrom(ModulesViewModel::class.java) ->
                ModulesViewModel(app.scanRepository, app.rulesetRepository) as T
            modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
                HistoryViewModel(app.scanRepository) as T
            modelClass.isAssignableFrom(ReportViewModel::class.java) ->
                ReportViewModel(requireNotNull(scanId), app.scanRepository) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(app.settingsDataStore, app.scanRepository) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
