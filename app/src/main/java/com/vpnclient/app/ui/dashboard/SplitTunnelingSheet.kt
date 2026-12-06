package com.vpnclient.app.ui.dashboard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpnclient.app.data.local.BypassAppItem
import com.vpnclient.app.data.local.PreferenceManager
import com.vpnclient.app.data.local.SplitTunnelingHelper
import com.vpnclient.app.ui.theme.LocalAppColors
import com.vpnclient.app.ui.theme.RingCoral
import com.vpnclient.app.ui.theme.RingPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitTunnelingBottomSheet(
    preferenceManager: PreferenceManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isInclusionMode by remember { mutableStateOf(preferenceManager.isSplitTunnelInclusion) }
    var showSystemApps by remember { mutableStateOf(false) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<BypassAppItem>>(emptyList()) }

    LaunchedEffect(showSystemApps) {
        isLoadingApps = true
        apps = withContext(Dispatchers.IO) {
            SplitTunnelingHelper.getInstalledUserApps(context, preferenceManager, showSystemApps)
        }
        isLoadingApps = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "مدیریت اپ‌ها (Split Tunneling)",
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Mode Selector: Persian-only with clear explanation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.background)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (!isInclusionMode) RingPurple else Color.Transparent)
                        .clickable {
                            isInclusionMode = false
                            preferenceManager.isSplitTunnelInclusion = false
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "همه اپ‌ها جز انتخابی‌ها",
                        color = if (!isInclusionMode) Color.White else colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isInclusionMode) RingPurple else Color.Transparent)
                        .clickable {
                            isInclusionMode = true
                            preferenceManager.isSplitTunnelInclusion = true
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "فقط اپ‌های انتخابی",
                        color = if (isInclusionMode) Color.White else colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isInclusionMode)
                    "فقط اپلیکیشن‌های تیک‌خورده از فیلترشکن عبور می‌کنند و بقیه مستقیم هستند."
                else
                    "اپلیکیشن‌های تیک‌خورده بدون فیلترشکن (مستقیم) و بقیه از فیلترشکن عبور می‌کنند.",
                color = colors.textSecondary,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Show System Apps Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "نمایش اپ‌های سیستمی",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Switch(
                    checked = showSystemApps,
                    onCheckedChange = { showSystemApps = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RingCoral)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (isLoadingApps) {
                // Skeleton Loading UI
                val shimmer = rememberInfiniteTransition(label = "skeleton")
                val alpha by shimmer.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 0.85f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(750, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "skeleton_alpha"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(6) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(alpha)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF1F5F9))
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.5f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFCBD5E1))
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.35f)
                                        .height(9.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFE2E8F0))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFCBD5E1))
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF8FAFC))
                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                                .clickable {
                                    val nextSet = preferenceManager.disallowedApps.toMutableSet()
                                    if (app.isBypassed) nextSet.remove(app.packageName) else nextSet.add(app.packageName)
                                    preferenceManager.disallowedApps = nextSet
                                    apps = apps.map {
                                        if (it.packageName == app.packageName) it.copy(isBypassed = !app.isBypassed) else it
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = app.packageName,
                                    color = colors.textMuted,
                                    fontSize = 10.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Checkbox(
                                checked = app.isBypassed,
                                onCheckedChange = { checked ->
                                    val nextSet = preferenceManager.disallowedApps.toMutableSet()
                                    if (checked) nextSet.add(app.packageName) else nextSet.remove(app.packageName)
                                    preferenceManager.disallowedApps = nextSet
                                    apps = apps.map {
                                        if (it.packageName == app.packageName) it.copy(isBypassed = checked) else it
                                    }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = RingCoral)
                            )
                        }
                    }
                }
            }
        }
    }
}
