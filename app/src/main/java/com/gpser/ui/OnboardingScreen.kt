package com.gpser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gpser.ui.haptics.rememberGpserHaptics
import com.gpser.ui.theme.GpserColors

@Composable
fun OnboardingScreen(
    isMockAppSelected: Boolean,
    isSystemLocationEnabled: Boolean,
    missingLocationPermissions: List<String>,
    areNotificationsEnabled: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    canDrawOverlays: Boolean,
    onOpenDeveloperOptions: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRefreshStatus: () -> Unit,
    onContinue: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val locationPermissionsReady = missingLocationPermissions.isEmpty()
    val requiredReady = onboardingRequiredStepsReady(
        isMockAppSelected = isMockAppSelected,
        isSystemLocationEnabled = isSystemLocationEnabled,
        missingLocationPermissions = missingLocationPermissions,
    )

    Scaffold(
        containerColor = GpserColors.SoftSurface,
        bottomBar = {
            Surface(
                color = GpserColors.SoftSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                Button(
                    onClick = {
                        haptics.primaryConfirm()
                        onContinue()
                    },
                    enabled = !locationPermissionsReady || requiredReady,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .height(50.dp)
                        .testTag("onboarding_continue"),
                ) {
                    Text(if (locationPermissionsReady) "開始使用 GPSer" else "授予精確位置權限")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "系統設定",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = "完成必要權限後即可開始使用 GPSer",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GpserColors.SecondaryGray,
                )
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onRefreshStatus()
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "重新檢查",
                    tint = GpserColors.InkBlack,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        SectionLabel("必要設定")

        SetupItemCard(
            title = "指定模擬位置 App",
            detail = if (isMockAppSelected) {
                "已指定 GPSer"
            } else {
                "在開發人員選項中，將「模擬位置應用程式」設為 GPSer"
            },
            ready = isMockAppSelected,
            actionLabel = "開啟開發人員選項",
            onAction = onOpenDeveloperOptions,
        )

        SetupItemCard(
            title = "開啟系統定位",
            detail = if (isSystemLocationEnabled) {
                "系統定位服務已開啟"
            } else {
                "請開啟系統定位，供目標 App 讀取模擬座標"
            },
            ready = isSystemLocationEnabled,
            actionLabel = "開啟定位設定",
            onAction = onOpenLocationSettings,
        )

        SetupItemCard(
            title = "允許精確位置權限",
            detail = if (locationPermissionsReady) {
                "已授予精確位置權限"
            } else {
                "允許定位並開啟「使用精確位置」"
            },
            ready = locationPermissionsReady,
            actionLabel = "權限設定",
            onAction = onOpenAppSettings,
        )

        Spacer(modifier = Modifier.height(4.dp))

        SectionLabel("選用功能與背景省電")

        SetupItemCard(
            title = "懸浮搖桿權限",
            detail = if (canDrawOverlays) {
                "已允許顯示在其他應用程式上層"
            } else {
                "開啟後可在其他 App 上方直接使用懸浮搖桿移動"
            },
            ready = canDrawOverlays,
            actionLabel = "開啟懸浮窗權限",
            onAction = onOpenOverlaySettings,
        )

        SetupItemCard(
            title = "執行通知",
            detail = if (areNotificationsEnabled) {
                "已開啟前景通知"
            } else {
                "用來查看定位狀態，不開啟不影響運作"
            },
            ready = areNotificationsEnabled,
            actionLabel = "通知設定",
            onAction = onOpenNotificationSettings,
        )

        SetupItemCard(
            title = "電池最佳化例外",
            detail = if (isIgnoringBatteryOptimizations) {
                "已設為不受限制"
            } else {
                "若長時間背景導航容易被系統中止，可設為不受限制"
            },
            ready = isIgnoringBatteryOptimizations,
            actionLabel = "電池設定",
            onAction = onOpenBatterySettings,
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = GpserColors.SecondaryGray,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun SetupItemCard(
    title: String,
    detail: String,
    ready: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GpserColors.PureWhite,
        border = BorderStroke(0.5.dp, GpserColors.DividerGray),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (ready) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(GpserColors.InkBlack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "已完成",
                            tint = GpserColors.PureWhite,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = GpserColors.SecondaryGray,
            )
            if (!ready) {
                val itemHaptics = rememberGpserHaptics()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(
                        onClick = {
                            itemHaptics.buttonTap()
                            onAction()
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, GpserColors.BorderGray),
                    ) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}

internal fun onboardingRequiredStepsReady(
    isMockAppSelected: Boolean,
    isSystemLocationEnabled: Boolean,
    missingLocationPermissions: List<String>,
): Boolean {
    return isMockAppSelected && isSystemLocationEnabled && missingLocationPermissions.isEmpty()
}
