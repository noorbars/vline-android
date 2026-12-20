package com.vpnclient.app.ui.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vpnclient.app.R
import com.vpnclient.app.VpnApplication
import com.vpnclient.app.ui.components.PersianDigits
import com.vpnclient.app.ui.components.PulsingConnectButton
import com.vpnclient.app.ui.components.TrafficCard
import com.vpnclient.app.ui.theme.AccentAmber
import com.vpnclient.app.ui.theme.AccentGreen
import com.vpnclient.app.ui.theme.AccentRed
import com.vpnclient.app.ui.theme.LocalAppColors
import com.vpnclient.app.ui.theme.PrimaryBlue
import com.vpnclient.app.vpn.service.VpnState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onPermissionRequired: () -> Unit,
    onLoggedOut: () -> Unit,
    onThemeChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var showSplitTunnelingSheet by remember { mutableStateOf(false) }
    var showTechDetailsDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showReferralDialog by remember { mutableStateOf(false) }

    val versionName = remember(context) {
        try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "2.6"
        } catch (e: Exception) {
            "2.6"
        }
    }

    LaunchedEffect(Unit) {
        viewModel.silentCheckForUpdate(context)
        if (uiState.refCode.isNullOrBlank()) {
            viewModel.loadRenewInfo()
        }
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.syncApp(bypassCache = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Live connection timer
    val appPrefs = remember { (context.applicationContext as VpnApplication).preferenceManager }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    val isConnected = uiState.vpnState is VpnState.Connected

    LaunchedEffect(isConnected) {
        if (isConnected) {
            val startMs = appPrefs.vpnConnectedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    val shortUserLabel = remember(uiState.username, uiState.renewInfoData) {
        val subUser = uiState.renewInfoData?.subscription?.username?.takeIf { it.isNotBlank() && !it.contains("@") }
        val raw = subUser ?: uiState.username.trim()
        if (raw.contains("@")) raw.substringBefore("@") else raw.ifBlank { "کاربر وی‌لاین" }
    }

    val effectiveRefCode = uiState.refCode?.takeIf { it.isNotBlank() }
        ?: uiState.renewInfoData?.refCode?.takeIf { it.isNotBlank() }
        ?: appPrefs.refCode?.takeIf { it.isNotBlank() }
        ?: "در حال دریافت..."

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color.White,
                modifier = Modifier.width(300.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    // Drawer Header: Account Info
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(PrimaryBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shortUserLabel,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = uiState.username.ifBlank { "—" },
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("کد معرف", effectiveRefCode))
                                        Toast.makeText(context, "کد معرف کپی شد: $effectiveRefCode", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "کد معرف: $effectiveRefCode",
                                    color = PrimaryBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "کپی کد معرف",
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 0. Announcements & News
                    DrawerMenuItem(
                        icon = Icons.Default.Campaign,
                        title = "اطلاعیه‌ها و خبرها",
                        subtitle = if (uiState.hasUnreadAnnouncements) "پیام جدید دارید" else "آخرین اخبار و پیام‌های مهم",
                        badgeColor = if (uiState.hasUnreadAnnouncements) com.vpnclient.app.ui.theme.RingCoral else null,
                        showDot = uiState.hasUnreadAnnouncements,
                        onClick = {
                            scope.launch { drawerState.close() }
                            viewModel.openAnnouncementsSheet()
                        }
                    )

                    // 1. Split Tunneling
                    DrawerMenuItem(
                        icon = Icons.Default.Apps,
                        title = "مدیریت اپ‌های بدون فیلترشکن",
                        subtitle = "عبور مستقیم اپ‌های بانکی و ایرانی",
                        onClick = {
                            scope.launch { drawerState.close() }
                            showSplitTunnelingSheet = true
                        }
                    )

                    // 2. Technical Details & Speed Test
                    DrawerMenuItem(
                        icon = Icons.Default.Speed,
                        title = "جزئیات فنی و تست سرعت",
                        subtitle = "Ping، تاخیر واقعی و آدرس سرور",
                        onClick = {
                            scope.launch { drawerState.close() }
                            showTechDetailsDialog = true
                        }
                    )

                    // 3. Support
                    DrawerMenuItem(
                        icon = Icons.Default.SupportAgent,
                        title = "پشتیبانی آنلاین",
                        subtitle = "ارتباط مستقیم با تیم پشتیبانی",
                        onClick = {
                            scope.launch { drawerState.close() }
                            viewModel.setSupportSheetVisible(true)
                        }
                    )

                    // 5. Update & Version
                    DrawerMenuItem(
                        icon = Icons.Default.SystemUpdateAlt,
                        title = "بروزرسانی و نسخه برنامه",
                        subtitle = "نسخه فعلی: ${PersianDigits.convert(versionName)}" +
                            if (uiState.hasUpdateBanner) " (نسخه جدید موجود است)" else "",
                        badgeColor = if (uiState.hasUpdateBanner) AccentGreen else null,
                        showDot = uiState.hasUpdateBanner,
                        onClick = {
                            scope.launch { drawerState.close() }
                            viewModel.checkForUpdate(context)
                        }
                    )

                    Spacer(modifier = Modifier.weight(1f))
                    HorizontalDivider(color = colors.cardBorder, modifier = Modifier.padding(vertical = 12.dp))

                    // 6. Logout with confirmation
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentRed.copy(alpha = 0.1f))
                            .clickable {
                                scope.launch { drawerState.close() }
                                showLogoutDialog = true
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = AccentRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "خروج از حساب کاربری",
                            color = AccentRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // Subtle shade behind system status bar icons for readability on all devices
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(Color(0x180F172A))
                    .align(Alignment.TopCenter)
                    .zIndex(5f)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Compact Header (RTL: Hamburger Menu on Right, Status Pill + Short Name)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.card)
                                    .border(1.dp, colors.cardBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "منو",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (uiState.hasUnreadAnnouncements || uiState.hasUpdateBanner) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(com.vpnclient.app.ui.theme.RingCoral)
                                        .border(1.5.dp, Color.White, CircleShape)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = shortUserLabel,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Small Connection Status Capsule
                    val pillColor = if (isConnected) AccentGreen else colors.textMuted
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(pillColor.copy(alpha = 0.14f))
                            .border(1.dp, pillColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(pillColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isConnected) "متصل" else "قطع",
                            color = pillColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Non-blocking Slim Update Banner
                AnimatedVisibility(visible = uiState.hasUpdateBanner && uiState.appUpdateInfo != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PrimaryBlue.copy(alpha = 0.15f))
                            .border(1.dp, PrimaryBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable { viewModel.checkForUpdate(context) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdateAlt,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "نسخه جدید (${uiState.appUpdateInfo?.latestVersion ?: ""}) آماده نصب است",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "نصب",
                            color = PrimaryBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 2. Route/Location Pills ABOVE Connect Button + Live Timer
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    // Route & Location Selector Pills + Force Sync Icon
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.15f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.card)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .clickable { viewModel.setRouteSheetVisible(true) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = uiState.selectedRoute.title,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(0.85f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.card)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .clickable { viewModel.setLocationSheetVisible(true) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(text = uiState.selectedLocation.flagEmoji, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = uiState.selectedLocation.countryName,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Force Sync Icon Button
                        IconButton(
                            onClick = { viewModel.forceSync() },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.card)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        ) {
                            if (uiState.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = PrimaryBlue,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "بروزرسانی فوری",
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    PulsingConnectButton(
                        vpnState = uiState.vpnState,
                        onClick = { viewModel.toggleConnection(context, onPermissionRequired) }
                    )

                    if (!isConnected && uiState.vpnState !is VpnState.Connecting) {
                        val floatTransition = rememberInfiniteTransition(label = "connect_float")
                        val floatOffset by floatTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = -6f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "float_y"
                        )
                        Row(
                            modifier = Modifier.offset(y = floatOffset.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = null,
                                tint = com.vpnclient.app.ui.theme.RingCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "اتصال",
                                color = com.vpnclient.app.ui.theme.RingCoral,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Live Connection Timer (00:00:00)
                    val hrs = elapsedSeconds / 3600
                    val mins = (elapsedSeconds % 3600) / 60
                    val secs = elapsedSeconds % 60
                    val timerFormatted = String.format("%02d:%02d:%02d", hrs, mins, secs)

                    Text(
                        text = PersianDigits.convert(timerFormatted),
                        color = if (isConnected) AccentGreen else colors.textSecondary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )

                    if (uiState.vpnState is VpnState.Error) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = (uiState.vpnState as VpnState.Error).message,
                            color = AccentRed,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { viewModel.toggleConnection(context, onPermissionRequired) }) {
                                Text("تلاش مجدد", color = PrimaryBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { viewModel.switchToBackupServerAndConnect(context, onPermissionRequired) }) {
                                Text("اتصال به سرور جایگزین", color = com.vpnclient.app.ui.theme.RingCoral, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 3. Bottom Section: Traffic Cards + Domestic Bypass + Renew Button + Referral Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TrafficCard(userProfile = uiState.userProfile)

                    Spacer(modifier = Modifier.height(10.dp))

                    // Compact Domestic Traffic Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "سایت‌ها و اپ‌های ایرانی مستقیم",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "بدون نیاز به قطع فیلترشکن و بدون مصرف حجم",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = uiState.isIranBypassEnabled,
                            onCheckedChange = { viewModel.toggleIranBypass(context) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentGreen,
                                uncheckedThumbColor = colors.textMuted,
                                uncheckedTrackColor = colors.background
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Free 1-day (1 GB) Trial Card (ONLY for eligible new users without active sub)
                    val hasActiveSub = (uiState.userProfile?.remainingDays ?: 0) > 0 && uiState.userProfile?.isExpired != true
                    if (uiState.canClaimTrial && !hasActiveSub) {
                        Button(
                            onClick = { viewModel.claimFreeTrial(context) },
                            enabled = !uiState.isClaimingTrial,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = com.vpnclient.app.ui.theme.RingPurple)
                        ) {
                            if (uiState.isClaimingTrial) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "در حال فعال‌سازی تست رایگان...",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CardGiftcard,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "دریافت تست رایگان ۱ روزه (۱ گیگ)",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Primary Solid Orange Button: تمدید اشتراک / خرید حجم (No gradients)
                    Button(
                        onClick = { viewModel.setRenewalSheetVisible(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = com.vpnclient.app.ui.theme.RingCoral)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Autorenew,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "تمدید اشتراک / خرید حجم",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Persistent Referral Card on Main Screen
                    val downloadUrl = "https://eltpro.ir/download"
                    val shareText = "سلام رفیق! 👋\nمن از وی‌لاین برای اتصال پرسرعت و بدون قطعی استفاده می‌کنم و خیلی راضیم. اگه تو هم دوست داری با تخفیف ویژه وصل بشی، موقع ثبت‌نام کد معرف من رو بزن:\n🎁 کد معرف: $effectiveRefCode\n📥 دانلود مستقیم اپلیکیشن:\n$downloadUrl"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                            .clickable {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("کد معرف", effectiveRefCode))
                                Toast.makeText(context, "کد معرف کپی شد: $effectiveRefCode", Toast.LENGTH_SHORT).show()
                                showReferralDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(com.vpnclient.app.ui.theme.RingPurple.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CardGiftcard,
                                    contentDescription = null,
                                    tint = com.vpnclient.app.ui.theme.RingPurple,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "دعوت از دوستان (۱۰٪ تخفیف دوست + ۱۰٪ خرید اول و ۵٪ تمدید تا ۱ سال)",
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2
                                )
                                Text(
                                    text = "کد معرف: $effectiveRefCode (کپی)",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "اشتراک‌گذاری کد معرف وی‌لاین"))
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "اشتراک‌گذاری",
                                tint = PrimaryBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Floating Toast Overlay
            AnimatedVisibility(
                visible = uiState.infoMessage != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
                    .zIndex(10f)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.card)
                        .border(1.dp, AccentGreen.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uiState.infoMessage ?: "",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    // Bottom Sheets & Dialogs
    if (uiState.isRouteSheetVisible) {
        RouteSelectorBottomSheet(
            selectedRoute = uiState.selectedRoute,
            onSelectRoute = { viewModel.selectRouteCategory(context, it) },
            onDismiss = { viewModel.setRouteSheetVisible(false) }
        )
    }

    if (uiState.isLocationSheetVisible) {
        LocationBottomSheet(
            selectedLocation = uiState.selectedLocation,
            locations = uiState.availableLocations,
            onSelectLocation = { viewModel.selectLocation(it) },
            onDismiss = { viewModel.setLocationSheetVisible(false) }
        )
    }

    if (uiState.isUpdateSheetVisible) {
        UpdateBottomSheet(
            isChecking = uiState.isCheckingUpdate,
            updateInfo = uiState.appUpdateInfo,
            errorMessage = uiState.updateErrorMessage,
            downloadProgress = uiState.downloadProgress,
            downloadedFile = uiState.downloadedApkFile,
            onCheckUpdate = { viewModel.checkForUpdate(context) },
            onStartDownload = { viewModel.startDownloadUpdate(context, it) },
            onInstall = { viewModel.installDownloadedUpdate(context, it) },
            onDismiss = { viewModel.setUpdateSheetVisible(false) }
        )
    }

    if (uiState.isRenewalSheetVisible) {
        RenewalBottomSheet(
            uiState = uiState,
            onDismiss = { viewModel.setRenewalSheetVisible(false) },
            onRefreshInfo = { viewModel.loadRenewInfo() },
            onResetOrderState = { viewModel.resetOrderState() },
            onSubmitOrder = { planId, planTitle, method, trackingCode, receiptBase64, note ->
                viewModel.submitOrderRenew(planId, planTitle, method, trackingCode, receiptBase64, note)
            },
            onCheckStatus = { orderId, orderNumber ->
                viewModel.checkOrderStatus(orderId, orderNumber)
            },
            onCouponCodeChanged = { viewModel.onCouponCodeChanged(it) },
            onValidateCoupon = { planId -> viewModel.validateCoupon(planId) },
            onClearCoupon = { viewModel.clearCoupon() },
            onUseWalletPartialChanged = { viewModel.onUseWalletPartialChanged(it) }
        )
    }

    if (uiState.isSupportSheetVisible) {
        SupportBottomSheet(
            username = uiState.username,
            onDismiss = { viewModel.setSupportSheetVisible(false) }
        )
    }

    if (showSplitTunnelingSheet) {
        SplitTunnelingBottomSheet(
            preferenceManager = appPrefs,
            onDismiss = { showSplitTunnelingSheet = false }
        )
    }

    if (uiState.isAnnouncementsSheetVisible) {
        AnnouncementsBottomSheet(
            announcements = uiState.announcements,
            isLoading = uiState.isLoadingAnnouncements,
            errorMessage = uiState.announcementsError,
            onRefresh = { viewModel.loadAnnouncements() },
            onDismiss = { viewModel.dismissAnnouncementsSheet() }
        )
    }

    if (showTechDetailsDialog) {
        val connectedDetails = (uiState.vpnState as? VpnState.Connected)?.details
        AlertDialog(
            onDismissRequest = { showTechDetailsDialog = false },
            containerColor = Color.White,
            title = {
                Text("جزئیات فنی و تست سرعت", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (connectedDetails != null) {
                        val delayText = if (connectedDetails.realDelayMs != null && connectedDetails.realDelayMs > 0) "${PersianDigits.convert(connectedDetails.realDelayMs)} ms" else "نامشخص"
                        val pingText = if (connectedDetails.pingMs != null && connectedDetails.pingMs > 0) "${PersianDigits.convert(connectedDetails.pingMs)} ms" else "نامشخص"
                        Text("پروتکل: ${connectedDetails.protocol}", color = colors.textPrimary, fontSize = 13.sp)
                        Text("سرور: ${connectedDetails.serverAddress.ifBlank { "—" }}", color = colors.textSecondary, fontSize = 13.sp)
                        Text("پینگ (Ping): $pingText", color = AccentGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("تاخیر واقعی (Real Delay): $delayText", color = PrimaryBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text("برای مشاهده پینگ و جزئیات سرور، ابتدا VPN را متصل کنید.", color = colors.textSecondary, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                if (connectedDetails != null) {
                    TextButton(onClick = { viewModel.retestMetrics(context) }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تست مجدد", color = PrimaryBlue)
                    }
                }
                TextButton(onClick = { showTechDetailsDialog = false }) {
                    Text("بستن", color = colors.textSecondary)
                }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = Color.White,
            title = {
                Text("خروج از حساب کاربری", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text("آیا از خروج مطمئن هستید؟", color = colors.textSecondary, fontSize = 13.sp)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout(context)
                        onLoggedOut()
                    }
                ) {
                    Text("بله، خروج", color = AccentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("انصراف", color = colors.textSecondary)
                }
            }
        )
    }

    if (showReferralDialog) {
        AlertDialog(
            onDismissRequest = { showReferralDialog = false },
            containerColor = Color.White,
            title = {
                Text("با دعوت دوستانت به وی‌لاین:", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "۱۰٪ تخفیف خرید اول برای دوست شما + ۱۰٪ پورسانت خرید اول و ۵٪ پورسانت تمدیدها تا ۱ سال برای شما.\n\n" +
                           "پاداش‌ها در کیف پول شما ذخیره می‌شود و می‌توانید با آن سرویس‌های خودتان را خریداری یا تمدید کنید.",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showReferralDialog = false }) {
                    Text("متوجه شدم", color = PrimaryBlue, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun DrawerMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badgeColor: Color? = null,
    showDot: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeColor ?: colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .clip(CircleShape)
                        .background(com.vpnclient.app.ui.theme.RingCoral)
                        .border(1.dp, Color.White, CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = badgeColor ?: colors.textMuted,
                fontSize = 11.sp
            )
        }
    }
}
