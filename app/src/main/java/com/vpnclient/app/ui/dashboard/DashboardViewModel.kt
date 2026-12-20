package com.vpnclient.app.ui.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpnclient.app.data.local.PreferenceManager
import com.vpnclient.app.data.model.AppUpdateInfo
import com.vpnclient.app.data.model.LocationManager
import com.vpnclient.app.data.model.ServerLocation
import com.vpnclient.app.data.repository.AuthRepository
import com.vpnclient.app.data.repository.SubscriptionRepository
import com.vpnclient.app.data.updater.UpdateManager
import com.vpnclient.app.vpn.core.RouteCategory
import com.vpnclient.app.vpn.service.VpnState
import com.vpnclient.app.vpn.service.XrayVpnService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class DashboardViewModel(
    private val authRepository: AuthRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DashboardUiState(
            username = authRepository.getCachedUsername(),
            userProfile = subscriptionRepository.getCachedProfile(),
            isIranBypassEnabled = preferenceManager.isIranBypassEnabled,
            selectedRoute = RouteCategory.fromKey(preferenceManager.selectedRouteCategory),
            selectedLocation = LocationManager.getActiveLocation(preferenceManager.selectedLocationId)
        )
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var toastJob: Job? = null

    fun showToast(message: String, durationMs: Long = 3000L) {
        toastJob?.cancel()
        _uiState.update { it.copy(infoMessage = message) }
        toastJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { it.copy(infoMessage = null) }
        }
    }

    init {
        // Collect real-time VPN service state
        viewModelScope.launch {
            XrayVpnService.vpnState.collect { state ->
                _uiState.update { it.copy(vpnState = state) }
            }
        }

        // Load cached servers immediately (Stale-While-Revalidate)
        loadCachedServers()

        // Auto-refresh config and quota on startup
        refreshData()
        syncApp(bypassCache = false)
    }

    private fun loadCachedServers() {
        val json = preferenceManager.cachedServersJson ?: return
        try {
            val type = com.google.gson.reflect.TypeToken.getParameterized(
                List::class.java,
                com.vpnclient.app.data.api.models.ServerDto::class.java
            ).type
            val dtos: List<com.vpnclient.app.data.api.models.ServerDto> = com.google.gson.Gson().fromJson(json, type)
            if (dtos.isNotEmpty()) {
                val mapped = dtos.map { dto ->
                    ServerLocation(
                        id = dto.id,
                        countryName = dto.countryName,
                        flagEmoji = dto.flagEmoji,
                        isAvailable = dto.isAvailable,
                        latencyLabel = dto.latencyLabel
                    )
                }
                val currentSel = mapped.find { it.id == preferenceManager.selectedLocationId } ?: mapped.first()
                _uiState.update { it.copy(availableLocations = mapped, selectedLocation = currentSel) }
            }
        } catch (_: Exception) {}
    }

    private var lastSyncMs: Long = 0L

    fun syncApp(bypassCache: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!bypassCache && now - lastSyncMs < 20_000L) return
        lastSyncMs = now
        viewModelScope.launch {
            try {
                val api = com.vpnclient.app.data.api.ApiClient.getService(preferenceManager)
                val username = authRepository.getCachedUsername()
                val res = api.appSync(username)
                if (res.isSuccessful && res.body()?.success == true) {
                    val data = res.body()?.data
                    val servers = data?.servers
                    if (!servers.isNullOrEmpty()) {
                        preferenceManager.cachedServersJson = com.google.gson.Gson().toJson(servers)
                        val mapped = servers.map { dto ->
                            ServerLocation(
                                id = dto.id,
                                countryName = dto.countryName,
                                flagEmoji = dto.flagEmoji,
                                isAvailable = dto.isAvailable,
                                latencyLabel = dto.latencyLabel
                            )
                        }
                        val currentSel = mapped.find { it.id == _uiState.value.selectedLocation.id } ?: mapped.first()
                        _uiState.update { it.copy(availableLocations = mapped, selectedLocation = currentSel) }
                    }
                    if (!data?.refCode.isNullOrBlank()) {
                        preferenceManager.refCode = data?.refCode
                        _uiState.update { it.copy(refCode = data?.refCode) }
                    }
                    val latestAnnId = data?.latestAnnouncementId ?: 0
                    val hasUnread = latestAnnId > preferenceManager.lastSeenAnnouncementId
                    _uiState.update {
                        it.copy(
                            canClaimTrial = data?.canClaimTrial == true,
                            hasUnreadAnnouncements = hasUnread
                        )
                    }
                    if (bypassCache) {
                        showToast("اطلاعات و سرورها بروزرسانی شد")
                    }
                }
            } catch (_: Exception) {
                if (bypassCache) showToast("خطا در ارتباط با سرور")
            }
        }
    }

    private fun getHashedDeviceId(context: Context): String {
        val rawId = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ANDROID_ID
        ) ?: "unknown_device"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("vline_trial_salt_v1:$rawId".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun claimFreeTrial(context: Context) {
        if (_uiState.value.isClaimingTrial) return
        viewModelScope.launch {
            _uiState.update { it.copy(isClaimingTrial = true) }
            try {
                val api = com.vpnclient.app.data.api.ApiClient.getService(preferenceManager)
                val username = authRepository.getCachedUsername()
                val deviceId = getHashedDeviceId(context)
                val res = api.claimTrial(
                    com.vpnclient.app.data.api.models.TrialClaimRequest(
                        username = username,
                        deviceId = deviceId
                    )
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    val subUrl = body.data?.subUrl
                    if (!subUrl.isNullOrBlank()) {
                        preferenceManager.subUrl = subUrl
                    }
                    _uiState.update { it.copy(canClaimTrial = false, isClaimingTrial = false) }
                    showToast(body.message ?: "تست رایگان ۱ روزه (۱ گیگ) با موفقیت فعال شد!")
                    forceSync()
                } else {
                    val errMsg = body?.error ?: try {
                        val errJson = res.errorBody()?.string()
                        org.json.JSONObject(errJson ?: "{}").optString("error").takeIf { it.isNotBlank() }
                    } catch (_: Exception) { null } ?: "خطا در فعال‌سازی تست رایگان"
                    _uiState.update { it.copy(isClaimingTrial = false) }
                    showToast(errMsg)
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isClaimingTrial = false) }
                showToast("خطا در ارتباط با سرور. لطفاً دوباره تلاش کنید.")
            }
        }
    }

    fun openAnnouncementsSheet() {
        _uiState.update { it.copy(isAnnouncementsSheetVisible = true) }
        loadAnnouncements()
    }

    fun dismissAnnouncementsSheet() {
        _uiState.update { it.copy(isAnnouncementsSheetVisible = false) }
    }

    fun loadAnnouncements() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAnnouncements = true, announcementsError = null) }
            try {
                val api = com.vpnclient.app.data.api.ApiClient.getService(preferenceManager)
                val res = api.getAnnouncements()
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    val list = body.data?.announcements ?: emptyList()
                    val latestId = body.data?.latestId ?: (list.firstOrNull()?.id ?: 0)
                    if (latestId > preferenceManager.lastSeenAnnouncementId) {
                        preferenceManager.lastSeenAnnouncementId = latestId
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingAnnouncements = false,
                            announcements = list,
                            announcementsError = null,
                            hasUnreadAnnouncements = false
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoadingAnnouncements = false,
                            announcementsError = body?.error ?: "خطا در دریافت اطلاعیه‌ها"
                        )
                    }
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingAnnouncements = false,
                        announcementsError = "خطا در ارتباط با سرور. لطفاً دوباره تلاش کنید."
                    )
                }
            }
        }
    }

    fun forceSync() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            syncApp(bypassCache = true)
            subscriptionRepository.refreshSubscription()
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    userProfile = subscriptionRepository.getCachedProfile()
                )
            }
        }
    }

    fun switchToBackupServerAndConnect(context: Context, onPermissionRequired: () -> Unit) {
        val currentId = _uiState.value.selectedLocation.id
        val backup = _uiState.value.availableLocations.firstOrNull { it.id != currentId && it.isAvailable }
        if (backup != null) {
            selectLocation(backup)
            showToast("در حال اتصال به سرور جایگزین (${backup.countryName})...")
        } else {
            showToast("در حال تلاش مجدد برای اتصال...")
        }
        val config = subscriptionRepository.getCachedConfig()
        if (!config.isNullOrBlank()) {
            val targetConfig = if (backup != null) {
                val filteredLines = config.lines().filter { line ->
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("vless://", ignoreCase = true)) return@filter false
                    val lower = trimmed.lowercase()
                    lower.contains(backup.countryName.lowercase()) || lower.contains(backup.id.lowercase())
                }
                if (filteredLines.isNotEmpty()) filteredLines.joinToString("\n") else config
            } else {
                config
            }
            val vpnIntent = android.net.VpnService.prepare(context)
            if (vpnIntent != null) {
                onPermissionRequired()
            } else {
                XrayVpnService.start(context, targetConfig, _uiState.value.selectedRoute.key)
            }
        }
    }

    fun refreshData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val result = subscriptionRepository.refreshSubscription()
            val updatedProfile = subscriptionRepository.getCachedProfile()
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    userProfile = updatedProfile,
                    username = authRepository.getCachedUsername()
                )
            }
            if (result.isSuccess) {
                showToast("پیکربندی با موفقیت به روز رسانی شد")
            }
        }
    }

    fun toggleIranBypass(context: Context) {
        val current = _uiState.value.isIranBypassEnabled
        val updated = !current
        preferenceManager.isIranBypassEnabled = updated
        _uiState.update {
            it.copy(isIranBypassEnabled = updated)
        }
        showToast(if (updated) "اینترنت نیم‌بها برای سایت‌های داخلی فعال شد" else "حالت ترافیک تمام بین‌الملل فعال شد")

        // If currently connected, reload config to apply routing rules immediately
        if (_uiState.value.vpnState is VpnState.Connected) {
            val config = subscriptionRepository.getCachedConfig()
            if (!config.isNullOrBlank()) {
                XrayVpnService.reloadConfig(context, config)
            }
        }
    }

    fun selectRouteCategory(context: Context, category: RouteCategory) {
        preferenceManager.selectedRouteCategory = category.key
        _uiState.update {
            it.copy(
                selectedRoute = category,
                isRouteSheetVisible = false
            )
        }
        showToast("مسیر فعال: ${category.title}")

        // If currently connected or connecting, reload tunnel with new route
        val currentState = _uiState.value.vpnState
        if (currentState is VpnState.Connected || currentState is VpnState.Connecting) {
            val config = subscriptionRepository.getCachedConfig()
            if (!config.isNullOrBlank()) {
                XrayVpnService.reloadRoute(context, config, category.key)
            }
        }
    }

    fun selectLocation(location: ServerLocation) {
        if (!location.isAvailable) return
        preferenceManager.selectedLocationId = location.id
        _uiState.update {
            it.copy(
                selectedLocation = location,
                isLocationSheetVisible = false
            )
        }
        showToast("سرور انتخاب شده: ${location.countryName}")
    }

    fun setRouteSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isRouteSheetVisible = visible) }
    }

    fun setLocationSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isLocationSheetVisible = visible) }
    }

    fun toggleConnection(context: Context, onPermissionRequired: () -> Unit) {
        when (_uiState.value.vpnState) {
            is VpnState.Disconnected, is VpnState.Error -> {
                val config = subscriptionRepository.getCachedConfig()
                if (config.isNullOrBlank()) {
                    showToast("پیکربندی دریافت نشده است. لطفاً بروزرسانی کنید.")
                    return
                }
                val vpnIntent = android.net.VpnService.prepare(context)
                if (vpnIntent != null) {
                    onPermissionRequired()
                } else {
                    XrayVpnService.start(context, config, _uiState.value.selectedRoute.key)
                }
            }
            is VpnState.Connected, is VpnState.Connecting -> {
                XrayVpnService.stop(context)
            }
        }
    }

    fun startVpnWithPreparedPermission(context: Context) {
        val config = subscriptionRepository.getCachedConfig() ?: return
        XrayVpnService.start(context, config, _uiState.value.selectedRoute.key)
    }

    fun retestMetrics(context: Context) {
        XrayVpnService.retestMetrics(context)
    }

    // In-App Update Management
    private var hasCheckedUpdateThisSession = false

    fun setUpdateSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isUpdateSheetVisible = visible) }
    }

    fun silentCheckForUpdate(context: Context) {
        if (hasCheckedUpdateThisSession) return
        hasCheckedUpdateThisSession = true
        viewModelScope.launch {
            val updateManager = UpdateManager(context)
            val currentVersion = try {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                pInfo.versionName ?: "1.1"
            } catch (e: Exception) {
                "1.1"
            }

            val result = updateManager.checkForUpdate(currentVersion)
            if (result.isSuccess) {
                val info = result.getOrNull()
                if (info?.hasUpdate == true) {
                    _uiState.update {
                        it.copy(
                            hasUpdateBanner = true,
                            isCheckingUpdate = false,
                            appUpdateInfo = info,
                            updateErrorMessage = null
                        )
                    }
                }
            }
        }
    }

    fun toggleTheme(onThemeChanged: (Boolean) -> Unit) {
        val next = !_uiState.value.isDarkTheme
        preferenceManager.isDarkTheme = next
        _uiState.update { it.copy(isDarkTheme = next) }
        onThemeChanged(next)
    }

    fun checkForUpdate(context: Context) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUpdateSheetVisible = true,
                    isCheckingUpdate = true,
                    updateErrorMessage = null,
                    downloadProgress = -1,
                    downloadedApkFile = null
                )
            }

            val updateManager = UpdateManager(context)
            val currentVersion = try {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                pInfo.versionName ?: "1.1"
            } catch (e: Exception) {
                "1.1"
            }

            val result = updateManager.checkForUpdate(currentVersion)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        appUpdateInfo = result.getOrNull()
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        updateErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "خطا در ارتباط با سرور بروزرسانی"
                    )
                }
            }
        }
    }

    fun startDownloadUpdate(context: Context, updateInfo: AppUpdateInfo) {
        val downloadUrl = updateInfo.downloadUrl ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(downloadProgress = 0, updateErrorMessage = null) }
            val updateManager = UpdateManager(context)
            val targetName = "VLineClient-v${updateInfo.latestVersion}.apk"

            val result = updateManager.downloadApk(
                downloadUrl = downloadUrl,
                targetFileName = targetName,
                onProgress = { percent, _, _ ->
                    _uiState.update { it.copy(downloadProgress = percent) }
                }
            )

            if (result.isSuccess) {
                val file = result.getOrNull()
                _uiState.update {
                    it.copy(
                        downloadProgress = 100,
                        downloadedApkFile = file
                    )
                }
                file?.let { updateManager.installApk(it) }
            } else {
                _uiState.update {
                    it.copy(
                        downloadProgress = -1,
                        updateErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "خطا در دانلود فایل بروزرسانی"
                    )
                }
            }
        }
    }

    fun installDownloadedUpdate(context: Context, file: File) {
        val updateManager = UpdateManager(context)
        updateManager.installApk(file)
    }

    fun setRenewalSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                isRenewalSheetVisible = visible,
                isSubmittingRenewal = false,
                renewalSubmittedSuccess = false,
                isWalletRenewSuccess = false,
                renewalErrorMessage = null,
                couponCodeInput = "",
                appliedCoupon = null,
                couponError = null,
                useWalletPartial = false
            )
        }
        if (visible) {
            // If previous order was completed or cancelled, clear it so form opens cleanly
            if (_uiState.value.activeOrderStatus?.isApproved == true || _uiState.value.activeOrderStatus?.isCancelled == true) {
                _uiState.update {
                    it.copy(
                        activeOrderStatus = null,
                        submittedOrderId = null,
                        submittedOrderNumber = null
                    )
                }
            }
            loadRenewInfo()
        }
    }

    fun resetOrderState() {
        _uiState.update {
            it.copy(
                submittedOrderId = null,
                submittedOrderNumber = null,
                activeOrderStatus = null,
                renewalSubmittedSuccess = false,
                isWalletRenewSuccess = false,
                renewalErrorMessage = null,
                couponCodeInput = "",
                appliedCoupon = null,
                couponError = null,
                useWalletPartial = false,
                renewInfoData = it.renewInfoData?.copy(pendingOrder = null)
            )
        }
        loadRenewInfo()
    }

    fun onUseWalletPartialChanged(enabled: Boolean) {
        _uiState.update { it.copy(useWalletPartial = enabled) }
    }

    fun onCouponCodeChanged(code: String) {
        _uiState.update { it.copy(couponCodeInput = code, couponError = null) }
    }

    fun clearCoupon() {
        _uiState.update { it.copy(couponCodeInput = "", appliedCoupon = null, couponError = null) }
    }

    fun validateCoupon(planId: String) {
        val code = _uiState.value.couponCodeInput.trim()
        if (code.isBlank()) {
            _uiState.update { it.copy(couponError = "لطفاً کد تخفیف را وارد کنید") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isValidatingCoupon = true, couponError = null) }
            val result = subscriptionRepository.validateCoupon(code, planId)
            result.fold(
                onSuccess = { couponData ->
                    _uiState.update {
                        it.copy(
                            isValidatingCoupon = false,
                            appliedCoupon = couponData,
                            couponError = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isValidatingCoupon = false,
                            appliedCoupon = null,
                            couponError = err.localizedMessage ?: "کد تخفیف نامعتبر است"
                        )
                    }
                }
            )
        }
    }

    fun loadRenewInfo() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRenewInfo = true, renewInfoError = null) }
            val result = subscriptionRepository.getRenewInfo()
            if (result.isSuccess) {
                val data = result.getOrNull()
                val resolvedRef = data?.refCode ?: data?.subscription?.refCode
                if (!resolvedRef.isNullOrBlank()) {
                    preferenceManager.refCode = resolvedRef
                }
                _uiState.update {
                    it.copy(
                        isLoadingRenewInfo = false,
                        renewInfoData = data,
                        renewInfoError = null,
                        refCode = resolvedRef ?: preferenceManager.refCode ?: it.refCode,
                        submittedOrderId = data?.pendingOrder?.orderId,
                        submittedOrderNumber = data?.pendingOrder?.orderNumber,
                        username = authRepository.getCachedUsername()
                    )
                }
                // If there's an existing pending order, check its latest status
                if (data?.pendingOrder != null) {
                    checkOrderStatus(orderId = data.pendingOrder.orderId, orderNumber = data.pendingOrder.orderNumber)
                } else if (_uiState.value.activeOrderStatus?.isCancelled == true || _uiState.value.activeOrderStatus?.isApproved == true) {
                    // Previous order was completed/cancelled and there is no active pending order on server
                    _uiState.update {
                        it.copy(
                            activeOrderStatus = null,
                            submittedOrderId = null,
                            submittedOrderNumber = null
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingRenewInfo = false,
                        renewInfoError = result.exceptionOrNull()?.localizedMessage ?: "خطا در دریافت اطلاعات تمدید"
                    )
                }
            }
        }
    }

    fun submitOrderRenew(
        planId: String,
        planTitle: String,
        paymentMethod: String, // "wallet" or "card"
        trackingCode: String? = null,
        receiptBase64: String? = null,
        note: String? = null
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmittingRenewal = true,
                    renewalErrorMessage = null,
                    renewalSubmittedSuccess = false,
                    isWalletRenewSuccess = false
                )
            }

            val result = subscriptionRepository.submitOrderRenew(
                planId = planId,
                paymentMethod = paymentMethod,
                trackingCode = trackingCode,
                receiptBase64 = receiptBase64,
                note = note,
                couponCode = _uiState.value.appliedCoupon?.code,
                useWallet = _uiState.value.useWalletPartial || paymentMethod == "wallet"
            )

            if (result.isSuccess) {
                val response = result.getOrNull()
                val isWallet = paymentMethod == "wallet" && response?.isApproved == true
                _uiState.update {
                    it.copy(
                        isSubmittingRenewal = false,
                        renewalSubmittedSuccess = true,
                        isWalletRenewSuccess = isWallet,
                        renewalPlanName = planTitle,
                        submittedOrderId = response?.orderId,
                        submittedOrderNumber = response?.orderNumber ?: "VL-RENEW",
                        renewalErrorMessage = null
                    )
                }
                if (isWallet) {
                    // Instantly refresh subscription on dashboard
                    refreshData()
                    loadRenewInfo()
                } else {
                    // Check order status and start polling
                    response?.orderId?.let { oId ->
                        checkOrderStatus(orderId = oId, orderNumber = response.orderNumber)
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSubmittingRenewal = false,
                        renewalErrorMessage = result.exceptionOrNull()?.localizedMessage ?: "خطا در ثبت سفارش تمدید"
                    )
                }
            }
        }
    }

    fun checkOrderStatus(orderId: Long? = null, orderNumber: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingOrderStatus = true) }
            val result = subscriptionRepository.getOrderStatus(orderId = orderId, orderNumber = orderNumber)
            if (result.isSuccess) {
                val statusData = result.getOrNull()
                _uiState.update {
                    it.copy(
                        isCheckingOrderStatus = false,
                        activeOrderStatus = statusData
                    )
                }
                if (statusData?.isApproved == true) {
                    // Order approved! Update dashboard and subscription
                    refreshData()
                }
            } else {
                _uiState.update { it.copy(isCheckingOrderStatus = false) }
            }
        }
    }

    fun setSupportSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isSupportSheetVisible = visible) }
    }

    fun submitRenewalRequest(
        plan: RenewalPlan,
        trackingCode: String,
        receiptBase64: String?,
        note: String
    ) {
        submitOrderRenew(
            planId = plan.id,
            planTitle = plan.title,
            paymentMethod = "card",
            trackingCode = trackingCode,
            receiptBase64 = receiptBase64,
            note = note
        )
    }

    fun logout(context: Context) {
        XrayVpnService.stop(context)
        authRepository.logout()
    }
}
