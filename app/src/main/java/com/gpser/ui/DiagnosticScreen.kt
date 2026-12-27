package com.gpser.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gpser.model.DiagnosticLocation
import com.gpser.model.DiagnosticSnapshot
import com.gpser.model.DiagnosticVerdictStatus
import com.gpser.model.FixedPointReadinessSnapshot
import com.gpser.model.FixedPointReadinessState
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.RestorationState
import com.gpser.model.toCopyableDiagnosticReport
import com.gpser.model.toDiagnosticVerdict
import com.gpser.ui.haptics.rememberGpserHaptics
import com.gpser.ui.theme.GpserColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticScreen(
    snapshot: DiagnosticSnapshot,
    onRefresh: () -> Unit,
    onRestabilize: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberGpserHaptics()
    val verdict = snapshot.toDiagnosticVerdict()
    val report = snapshot.toCopyableDiagnosticReport()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GpserColors.SoftSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        haptics.buttonTap()
                        onBack()
                    },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = GpserColors.InkBlack)
                }
                Text("定位診斷", style = MaterialTheme.typography.headlineSmall)
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onRefresh()
                },
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "重新整理", tint = GpserColors.InkBlack)
            }
        }

        DiagnosticSectionCard(title = "診斷結論 · ${verdictStatusLabel(verdict.status)}") {
            Text(verdict.title, style = MaterialTheme.typography.titleMedium)
            if (verdict.blockers.isNotEmpty()) {
                verdict.blockers.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = GpserColors.StatusError) }
            }
            if (verdict.possibleCauses.isNotEmpty()) {
                verdict.possibleCauses.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = GpserColors.SecondaryGray) }
            }
        }

        snapshot.fixedPointReadiness?.let { readiness ->
            FixedPointSummaryCard(
                readiness = readiness,
                canRestabilize = snapshot.appState == MockState.Running || snapshot.appState == MockState.Paused,
                onRestabilize = onRestabilize,
            )
        }

        DiagnosticSectionCard(title = "定位通道") {
            KeyValueLine("整體狀態", snapshot.injectorOverallState.name)
            KeyValueLine("模式", movementModeLabel(snapshot.movementMode))
            KeyValueLine("停止還原", restorationStateLabel(snapshot.restorationState))
            snapshot.injectorStatuses.forEach { st ->
                KeyValueLine(st.displayName, "${st.state}${st.lastErrorCode?.let { " ($it)" } ?: ""}")
            }
            KeyValueLine("Fused 可用", if (snapshot.fusedAvailable) "是" else "否")
            KeyValueLine("Fused Mock", if (snapshot.fusedMockModeEnabled) "已開啟" else "關閉")
            snapshot.fusedLastError?.let {
                KeyValueLine("Fused 錯誤", it)
            }
        }

        DiagnosticSectionCard(title = "系統回傳快取") {
            ProviderSummaryLine("GPS", snapshot.gpsLastKnown)
            ProviderSummaryLine("Network", snapshot.networkLastKnown)
        }

        DiagnosticSectionCard(title = "裝置與環境") {
            KeyValueLine("裝置", "${snapshot.deviceManufacturer} ${snapshot.deviceModel}")
            KeyValueLine("Android", "${snapshot.androidVersion} (API ${snapshot.androidApiLevel})")
            KeyValueLine("模擬位置 App", if (snapshot.isMockAppSelected) "已設定" else "未設定")
            KeyValueLine("權限", if (snapshot.missingPermissions.isEmpty()) "完整" else snapshot.missingPermissions.joinToString())
            KeyValueLine("檢查時間", formatTime(snapshot.generatedAtMillis))
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    haptics.primaryConfirm()
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("GPSer 診斷報告", report))
                },
                shape = CircleShape,
                border = BorderStroke(1.dp, GpserColors.BorderGray),
                modifier = Modifier.weight(1f),
            ) {
                Text("複製報告")
            }
            Button(
                onClick = {
                    haptics.buttonTap()
                    onRefresh()
                },
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text("重新檢查")
            }
        }
    }
}

@Composable
private fun FixedPointSummaryCard(
    readiness: FixedPointReadinessSnapshot,
    canRestabilize: Boolean,
    onRestabilize: () -> Unit,
) {
    DiagnosticSectionCard(title = "固定點穩定度 · ${readiness.score}/100") {
        KeyValueLine("狀態", fixedPointStateLabel(readiness.state))
        Text(readiness.summary, style = MaterialTheme.typography.bodySmall, color = GpserColors.SecondaryGray)
        KeyValueLine("GPS", readiness.gps.message)
        KeyValueLine("Network", readiness.network.message)
        KeyValueLine("Fused", readiness.fused.message)
        if (canRestabilize) {
            val haptics = rememberGpserHaptics()
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    haptics.primaryConfirm()
                    onRestabilize()
                },
                shape = CircleShape,
                border = BorderStroke(1.dp, GpserColors.BorderGray),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("重新穩定目前定位")
            }
        }
    }
}

@Composable
private fun DiagnosticSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GpserColors.PureWhite,
        border = BorderStroke(0.5.dp, GpserColors.DividerGray),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = GpserColors.SecondaryGray)
            content()
        }
    }
}

@Composable
private fun KeyValueLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = GpserColors.SecondaryGray)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProviderSummaryLine(name: String, location: DiagnosticLocation?) {
    if (location == null) {
        KeyValueLine(name, "無可讀取位置")
    } else {
        KeyValueLine(
            name,
            "%.5f, %.5f (mock=%s)".format(location.latitude, location.longitude, location.isMock),
        )
    }
}

private fun verdictStatusLabel(status: DiagnosticVerdictStatus): String {
    return when (status) {
        DiagnosticVerdictStatus.Ok -> "正常"
        DiagnosticVerdictStatus.Warning -> "需確認"
        DiagnosticVerdictStatus.Blocked -> "受阻"
    }
}

private fun fixedPointStateLabel(state: FixedPointReadinessState): String {
    return when (state) {
        FixedPointReadinessState.IDLE -> "未啟動"
        FixedPointReadinessState.STARTING -> "啟動中"
        FixedPointReadinessState.BURSTING -> "快速寫入中"
        FixedPointReadinessState.SETTLING -> "穩定中"
        FixedPointReadinessState.READY -> "已穩定"
        FixedPointReadinessState.DEGRADED -> "部分可用"
        FixedPointReadinessState.BLOCKED -> "受阻"
        FixedPointReadinessState.STOPPED -> "已停止"
    }
}

private fun movementModeLabel(mode: MovementMode): String {
    return when (mode) {
        MovementMode.FIXED -> "固定定位"
        MovementMode.RANDOM_WALK -> "隨機步行"
        MovementMode.POINT_TO_POINT_NAV -> "點到點導航"
        MovementMode.CUSTOM_ROUTE -> "自訂路線"
    }
}

private fun restorationStateLabel(state: RestorationState): String {
    return when (state) {
        RestorationState.NOT_REQUESTED -> "未請求"
        RestorationState.CLEANING -> "正在關閉"
        RestorationState.RESTORED -> "已關閉"
        RestorationState.ATTENTION_REQUIRED -> "待確認"
    }
}

private fun formatTime(timeMillis: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timeMillis))
}
