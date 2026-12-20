package com.vpnclient.app.vpn.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.vpnclient.app.MainActivity
import com.vpnclient.app.R
import com.vpnclient.app.VpnApplication
import com.vpnclient.app.vpn.core.LatencyTester
import com.vpnclient.app.vpn.core.RealDelayProbe
import com.vpnclient.app.vpn.core.RouteCategory
import com.vpnclient.app.vpn.core.RouteClassifier
import com.vpnclient.app.vpn.core.VlessConfig
import com.vpnclient.app.vpn.core.VlessParser
import com.vpnclient.app.vpn.core.XrayConfigBuilder
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class XrayVpnService : VpnService() {

    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())
    private val engineMutex = Mutex()
    private var connectJob: Job? = null
    @Volatile private var tunInterface: ParcelFileDescriptor? = null
    @Volatile private var coreController: CoreController? = null

    @Volatile private var activeConfig: VlessConfig? = null
    @Volatile private var activeCategory: RouteCategory? = null
    @Volatile private var lastRawConfigString: String? = null
    @Volatile private var lastRouteKey: String? = null
    @Volatile private var lastNetworkHandle: Long? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkChangeJob: Job? = null

    private class CoreCallback : CoreCallbackHandler {
        override fun startup(): Long = 0L
        override fun shutdown(): Long = 0L
        override fun onEmitStatus(l: Long, s: String?): Long {
            Log.d(TAG, "XrayCore [$l]: $s")
            return 0L
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "XrayVpnService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as VpnApplication
        when (intent?.action) {
            ACTION_CONNECT -> {
                val rawConfig = intent.getStringExtra(EXTRA_CONFIG) ?: app.preferenceManager.cachedSubscriptionConfig
                val routeKey = intent.getStringExtra(EXTRA_ROUTE_KEY) ?: app.preferenceManager.selectedRouteCategory
                if (!rawConfig.isNullOrBlank()) {
                    startTunnel(rawConfig, routeKey)
                } else {
                    _vpnState.value = VpnState.Error("پیکربندی سرور یافت نشد. لطفاً بروزرسانی کنید.")
                }
            }
            ACTION_DISCONNECT -> {
                stopTunnel()
            }
            ACTION_RELOAD_CONFIG, ACTION_RELOAD_ROUTE -> {
                val rawConfig = intent.getStringExtra(EXTRA_CONFIG) ?: app.preferenceManager.cachedSubscriptionConfig
                val routeKey = intent.getStringExtra(EXTRA_ROUTE_KEY) ?: app.preferenceManager.selectedRouteCategory
                if (!rawConfig.isNullOrBlank()) {
                    startTunnel(rawConfig, routeKey)
                }
            }
            ACTION_RETEST_METRICS -> {
                retestMetrics()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTunnel(rawConfigString: String, routeKey: String?) {
        connectJob?.cancel()
        _vpnState.value = VpnState.Connecting
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification("در حال اتصال به سرور..."),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification("در حال اتصال به سرور..."))
        }

        connectJob = serviceScope.launch {
            try {
                val app = application as VpnApplication
                val prefRouteKey = routeKey ?: app.preferenceManager.selectedRouteCategory
                val selectedCategory = RouteCategory.fromKey(prefRouteKey)
                val bypassIran = app.preferenceManager.isIranBypassEnabled

                // 1. Extract and parse all VLESS links from subscription
                val allConfigs = VlessParser.parseAll(rawConfigString)
                if (allConfigs.isEmpty()) {
                    unregisterNetworkWatcher()
                    _vpnState.value = VpnState.Error("پیکربندی معتبری در اشتراک شما یافت نشد")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }

                // 2. Establish TUN interface (if not already opened)
                if (tunInterface == null) {
                    val builder = Builder()
                        .setSession(getString(R.string.app_name))
                        .setMtu(1500)
                        .addAddress("26.26.26.1", 30)
                        .addRoute("0.0.0.0", 0)
                        .addDnsServer("1.1.1.1")
                        .addDnsServer("8.8.8.8")

                    try {
                        builder.addAddress("fdfe:dcba:9876::1", 126)
                        builder.addRoute("::", 0)
                    } catch (e: Exception) {
                        Log.w(TAG, "IPv6 route warning", e)
                    }

                    // Split Tunneling: Inclusion or Exclusion mode
                    try {
                        val prefs = app.preferenceManager
                        com.vpnclient.app.data.local.SplitTunnelingHelper.initDefaultBypassAppsIfNeeded(this@XrayVpnService, prefs)
                        val selectedApps = prefs.disallowedApps
                        if (prefs.isSplitTunnelInclusion && selectedApps.isNotEmpty()) {
                            var allowedCount = 0
                            for (allowedPkg in selectedApps) {
                                if (allowedPkg != packageName) {
                                    try {
                                        builder.addAllowedApplication(allowedPkg)
                                        allowedCount++
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                            if (allowedCount == 0) {
                                // All selected apps were uninstalled or invalid; prevent self-routing loop
                                builder.addDisallowedApplication(packageName)
                            }
                        } else {
                            builder.addDisallowedApplication(packageName)
                            for (bypassPkg in selectedApps) {
                                try {
                                    builder.addDisallowedApplication(bypassPkg)
                                } catch (_: Exception) {
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Split tunneling warning", e)
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        builder.setMetered(false)
                    }

                    val tun = builder.establish()
                    if (tun == null) {
                        unregisterNetworkWatcher()
                        _vpnState.value = VpnState.Error("مجوز ایجاد اینترفیس VPN صادر نشد")
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                    tunInterface = tun
                }

                val tunFd = tunInterface!!.fd
                val assetDir = File(filesDir, "xray_assets").apply { if (!exists()) mkdirs() }

                // 3. Connect according to selected mode
                var finalConfig: VlessConfig
                var finalCategory: RouteCategory
                var initialRealDelay: Long? = null

                if (selectedCategory == RouteCategory.SMART) {
                    // Smart Connection: Anti-packet-loss 2-probe Real Delay with Fast Early-Exit (<= 700ms)
                    // and Last Known Good route priority.
                    fun routeId(cfg: VlessConfig) = "${cfg.host}:${cfg.port}:${cfg.security}:${cfg.type}:${cfg.pbk}"
                    val rawCandidates = RouteClassifier.getSmartCandidates(allConfigs)
                    val lastGoodKey = app.preferenceManager.lastGoodRouteKey
                    val candidates = if (!lastGoodKey.isNullOrBlank()) {
                        val preferred = rawCandidates.filter { routeId(it.second) == lastGoodKey }
                        val rest = rawCandidates.filter { routeId(it.second) != lastGoodKey }
                        preferred + rest
                    } else {
                        rawCandidates
                    }

                    var bestConfig: VlessConfig? = null
                    var bestCategory: RouteCategory? = null
                    var bestResult: RealDelayProbe.ProbeResult? = null
                    var currentlyRunningConfig: VlessConfig? = null

                    updateNotification("در حال سنجش هوشمند مسیرها...")

                    for ((candidateCategory, candidateConfig) in candidates) {
                        Log.i(TAG, "Smart probe testing: ${candidateCategory.title} (${candidateConfig.host}:${candidateConfig.port})")

                        val candidateJson = XrayConfigBuilder.buildConfig(
                            vlessConfig = candidateConfig,
                            socksPort = SOCKS_PORT,
                            httpPort = HTTP_PORT,
                            bypassIran = bypassIran
                        )

                        try {
                            engineMutex.withLock {
                                stopXrayEngine()
                                currentlyRunningConfig = null
                                startXrayEngine(candidateJson, assetDir.absolutePath, tunFd)
                                currentlyRunningConfig = candidateConfig
                            }

                            // Brief settle window so local HTTP proxy (127.0.0.1:10809) finishes binding
                            delay(150L)

                            val result = RealDelayProbe.testRealDelayStable(
                                httpPort = HTTP_PORT,
                                timeoutMs = 2200L,
                                attempts = 2
                            )
                            Log.i(TAG, "Smart probe result for ${candidateCategory.name}: ${result.avgDelayMs}ms (${result.successCount}/${result.totalCount})")

                            if (result.isHealthy) {
                                val isBetter = bestResult == null ||
                                    (result.hasZeroPacketLoss && !bestResult.hasZeroPacketLoss) ||
                                    (result.hasZeroPacketLoss == bestResult.hasZeroPacketLoss && result.avgDelayMs < bestResult.avgDelayMs)

                                if (isBetter) {
                                    bestConfig = candidateConfig
                                    bestCategory = candidateCategory
                                    bestResult = result
                                }

                                // Fast Early-Exit: clean 0% packet loss route under 700ms
                                if (result.hasZeroPacketLoss && result.avgDelayMs <= 700L) {
                                    Log.i(TAG, "Smart early-exit selected ${candidateCategory.name} (${result.avgDelayMs}ms)")
                                    break
                                }
                            } else {
                                Log.w(TAG, "Candidate ${candidateCategory.name} failed both probes. Trying next...")
                                engineMutex.withLock {
                                    stopXrayEngine()
                                    currentlyRunningConfig = null
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.w(TAG, "Candidate ${candidateCategory.name} failed during startup/probe", e)
                            engineMutex.withLock {
                                stopXrayEngine()
                                currentlyRunningConfig = null
                            }
                        }
                    }

                    if (bestConfig != null && bestCategory != null && bestResult != null) {
                        finalConfig = bestConfig
                        finalCategory = bestCategory
                        initialRealDelay = bestResult.avgDelayMs
                        app.preferenceManager.lastGoodRouteKey = routeId(bestConfig)
                        if (currentlyRunningConfig != finalConfig) {
                            val winnerJson = XrayConfigBuilder.buildConfig(
                                vlessConfig = finalConfig,
                                socksPort = SOCKS_PORT,
                                httpPort = HTTP_PORT,
                                bypassIran = bypassIran
                            )
                            engineMutex.withLock {
                                stopXrayEngine()
                                startXrayEngine(winnerJson, assetDir.absolutePath, tunFd)
                            }
                        }
                    } else {
                        // Honest failure when ALL candidates fail (even with no backup server)
                        Log.w(TAG, "All smart probes failed. Reporting error instead of fake connected state.")
                        engineMutex.withLock { stopXrayEngine() }
                        try { tunInterface?.close() } catch (_: Exception) {}
                        tunInterface = null
                        unregisterNetworkWatcher()
                        app.preferenceManager.vpnConnectedAtMs = 0L
                        _vpnState.value = VpnState.Error("اتصال برقرار نشد. اینترنت خود را بررسی کنید و دوباره تلاش کنید.")
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                } else {
                    // Manual Route: Connect directly to the specific inbound
                    val classified = RouteClassifier.classify(allConfigs)
                    finalConfig = classified[selectedCategory] ?: allConfigs.first()
                    finalCategory = selectedCategory

                    val xrayJson = XrayConfigBuilder.buildConfig(
                        vlessConfig = finalConfig,
                        socksPort = SOCKS_PORT,
                        httpPort = HTTP_PORT,
                        bypassIran = bypassIran
                    )

                    engineMutex.withLock {
                        stopXrayEngine()
                        startXrayEngine(xrayJson, assetDir.absolutePath, tunFd)
                    }
                }

                activeConfig = finalConfig
                activeCategory = finalCategory
                lastRawConfigString = rawConfigString
                lastRouteKey = routeKey
                registerNetworkWatcher()

                // 4. Measure initial metrics (Ping & Real Delay)
                val ping = LatencyTester.testTcpPing(finalConfig.host, finalConfig.port, 2500)
                val realDelay = initialRealDelay ?: RealDelayProbe.testRealDelay(httpPort = HTTP_PORT, timeoutMs = 2500L)

                val details = buildConnectionDetails(finalConfig, finalCategory, realDelay, ping, isTesting = false)
                app.preferenceManager.vpnConnectedAtMs = System.currentTimeMillis()
                _vpnState.value = VpnState.Connected(details)
                updateNotification("متصل هستی (${details.protocol})")
                com.vpnclient.app.data.local.GeoUpdateWorker.scheduleWhenConnected(this@XrayVpnService)
                Log.i(TAG, "VPN Connected: ${details.protocol} | Ping: ${ping}ms | RealDelay: ${realDelay}ms")

            } catch (ce: CancellationException) {
                Log.d(TAG, "startTunnel job cancelled")
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: e.message ?: "خطا در اتصال به هسته VPN"
                Log.e(TAG, "Error starting tunnel", e)

                try {
                    tunInterface?.close()
                } catch (ignored: Exception) {}
                tunInterface = null
                unregisterNetworkWatcher()
                engineMutex.withLock { stopXrayEngine() }
                (application as VpnApplication).preferenceManager.vpnConnectedAtMs = 0L

                _vpnState.value = VpnState.Error(msg)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun retestMetrics() {
        val config = activeConfig ?: return
        val category = activeCategory ?: RouteCategory.SMART
        val currentConnected = _vpnState.value as? VpnState.Connected ?: return

        _vpnState.value = VpnState.Connected(currentConnected.details.copy(isTesting = true))

        serviceScope.launch {
            val ping = LatencyTester.testTcpPing(config.host, config.port, 2500)
            val realDelay = RealDelayProbe.testRealDelay(httpPort = HTTP_PORT, timeoutMs = 2500L)
            val updated = buildConnectionDetails(config, category, realDelay, ping, isTesting = false)
            _vpnState.value = VpnState.Connected(updated)
            Log.i(TAG, "Metrics refreshed: Ping: ${ping}ms | RealDelay: ${realDelay}ms")
        }
    }

    private fun buildConnectionDetails(
        config: VlessConfig,
        category: RouteCategory,
        realDelay: Long,
        ping: Long,
        isTesting: Boolean
    ): ConnectionDetails {
        val proto = when {
            config.port == 36689 || config.host.contains(":") -> "VLESS • IPv6"
            config.security.equals("reality", true) -> "VLESS • Reality"
            config.security.equals("tls", true) -> "VLESS • TLS"
            else -> "VLESS • ${config.security.uppercase()}"
        }

        val inboundTag = when (category) {
            RouteCategory.STABLE -> "مسیر اصلی"
            RouteCategory.FAST -> "مسیر پرسرعت"
            RouteCategory.SPECIAL_IR -> "مسیر ویژه همراه"
            RouteCategory.SMART -> "اتصال هوشمند"
        }

        return ConnectionDetails(
            protocol = proto,
            inboundRemark = inboundTag,
            serverAddress = "${config.host}:${config.port}",
            security = config.security.uppercase(),
            realDelayMs = if (realDelay > 0) realDelay else null,
            pingMs = if (ping > 0) ping else null,
            isTesting = isTesting
        )
    }

    private fun startXrayEngine(configJson: String, datDir: String, tunFd: Int) {
        try {
            Seq.setContext(applicationContext)
            Libv2ray.initCoreEnv(datDir, "")

            val controller = Libv2ray.newCoreController(CoreCallback())
                ?: throw IllegalStateException("ایجاد کنترلر هسته Xray ناموفق بود")

            coreController = controller
            controller.startLoop(configJson, tunFd)

            Log.i(TAG, "Libv2ray CoreController started successfully with TUN fd: $tunFd")
        } catch (e: Throwable) {
            val errorMsg = e.localizedMessage ?: e.message ?: e.toString()
            Log.e(TAG, "Error starting Xray engine", e)
            throw IllegalStateException("خطا در هسته Xray: $errorMsg")
        }
    }

    private fun stopXrayEngine() {
        try {
            coreController?.stopLoop()
            Log.i(TAG, "Libv2ray CoreController stopped")
        } catch (e: Throwable) {
            Log.w(TAG, "Notice on stopLoop: ${e.message}")
        } finally {
            coreController = null
        }
    }

    private fun registerNetworkWatcher() {
        if (networkCallback != null) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val handle = network.networkHandle
                    if (lastNetworkHandle == null) {
                        lastNetworkHandle = handle
                        return
                    }
                    if (handle == lastNetworkHandle) return
                    lastNetworkHandle = handle

                    // Physical network switched (e.g., Irancell IPv6 -> Home Wi-Fi IPv4)
                    networkChangeJob?.cancel()
                    networkChangeJob = serviceScope.launch {
                        kotlinx.coroutines.delay(1500L)
                        if (_vpnState.value is VpnState.Connected) {
                            val probe = RealDelayProbe.testRealDelayStable(
                                httpPort = HTTP_PORT,
                                timeoutMs = 2000L,
                                attempts = 2
                            )
                            if (!probe.isHealthy) {
                                val cfg = lastRawConfigString ?: return@launch
                                Log.i(TAG, "Network changed & both probes failed (e.g. IPv6->IPv4). Auto-reconnecting smartly...")
                                updateNotification("تغییر شبکه — در حال اتصال مجدد هوشمند...")
                                startTunnel(cfg, RouteCategory.SMART.key)
                            }
                        }
                    }
                }
            }
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register network callback: ${e.message}")
        }
    }

    private fun unregisterNetworkWatcher() {
        networkChangeJob?.cancel()
        networkChangeJob = null
        val cb = networkCallback ?: return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(cb)
        } catch (_: Exception) {}
        networkCallback = null
        lastNetworkHandle = null
    }

    private fun stopTunnel() {
        connectJob?.cancel()
        unregisterNetworkWatcher()
        stopXrayEngine()

        try {
            tunInterface?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing tun interface", e)
        }
        tunInterface = null
        activeConfig = null
        activeCategory = null
        lastRawConfigString = null
        lastRouteKey = null
        (application as VpnApplication).preferenceManager.vpnConnectedAtMs = 0L

        _vpnState.value = VpnState.Disconnected
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(statusText: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(this, XrayVpnService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        val disconnectPendingIntent = PendingIntent.getService(
            this, 1, disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, VpnApplication.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "قطع اتصال", disconnectPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(statusText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTunnel()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "XrayVpnService"
        private const val NOTIFICATION_ID = 1001
        private const val SOCKS_PORT = 10808
        private const val HTTP_PORT = 10809

        const val ACTION_CONNECT = "com.vpnclient.app.action.CONNECT"
        const val ACTION_DISCONNECT = "com.vpnclient.app.action.DISCONNECT"
        const val ACTION_RELOAD_CONFIG = "com.vpnclient.app.action.RELOAD_CONFIG"
        const val ACTION_RELOAD_ROUTE = "com.vpnclient.app.action.RELOAD_ROUTE"
        const val ACTION_RETEST_METRICS = "com.vpnclient.app.action.RETEST_METRICS"
        const val EXTRA_CONFIG = "extra_config"
        const val EXTRA_ROUTE_KEY = "extra_route_key"

        private val _vpnState = MutableStateFlow<VpnState>(VpnState.Disconnected)
        val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

        fun start(context: Context, rawConfig: String, routeKey: String? = null) {
            val intent = Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_CONNECT
                putExtra(EXTRA_CONFIG, rawConfig)
                if (routeKey != null) putExtra(EXTRA_ROUTE_KEY, routeKey)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }

        fun reloadConfig(context: Context, rawConfig: String) {
            val intent = Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_RELOAD_CONFIG
                putExtra(EXTRA_CONFIG, rawConfig)
            }
            context.startService(intent)
        }

        fun reloadRoute(context: Context, rawConfig: String, routeKey: String) {
            val intent = Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_RELOAD_ROUTE
                putExtra(EXTRA_CONFIG, rawConfig)
                putExtra(EXTRA_ROUTE_KEY, routeKey)
            }
            context.startService(intent)
        }

        fun retestMetrics(context: Context) {
            val intent = Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_RETEST_METRICS
            }
            context.startService(intent)
        }
    }
}
