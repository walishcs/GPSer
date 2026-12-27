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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gpser.R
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
    val clipLabel = stringResource(R.string.diag_report_clip_label)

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
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = GpserColors.InkBlack,
                    )
                }
                Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.headlineSmall)
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onRefresh()
                },
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_refresh),
                    tint = GpserColors.InkBlack,
                )
            }
        }

        DiagnosticSectionCard(
            title = stringResource(R.string.diag_verdict_header, verdictStatusLabel(verdict.status)),
        ) {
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

        DiagnosticSectionCard(title = stringResource(R.string.diag_section_channels)) {
            KeyValueLine(stringResource(R.string.diag_label_overall), snapshot.injectorOverallState.name)
            KeyValueLine(stringResource(R.string.diag_label_mode), movementModeLabel(snapshot.movementMode))
            KeyValueLine(stringResource(R.string.diag_label_restoration), restorationStateLabel(snapshot.restorationState))
            snapshot.injectorStatuses.forEach { st ->
                KeyValueLine(st.displayName, "${st.state}${st.lastErrorCode?.let { " ($it)" } ?: ""}")
            }
            KeyValueLine(
                stringResource(R.string.diag_label_fused_available),
                stringResource(if (snapshot.fusedAvailable) R.string.diag_yes else R.string.diag_no),
            )
            KeyValueLine(
                stringResource(R.string.diag_label_fused_mock),
                stringResource(if (snapshot.fusedMockModeEnabled) R.string.diag_enabled else R.string.diag_disabled),
            )
            snapshot.fusedLastError?.let {
                KeyValueLine(stringResource(R.string.diag_label_fused_error), it)
            }
        }

        DiagnosticSectionCard(title = stringResource(R.string.diag_section_cache)) {
            ProviderSummaryLine("GPS", snapshot.gpsLastKnown)
            ProviderSummaryLine("Network", snapshot.networkLastKnown)
        }

        DiagnosticSectionCard(title = stringResource(R.string.diag_section_device)) {
            KeyValueLine(stringResource(R.string.diag_label_device), "${snapshot.deviceManufacturer} ${snapshot.deviceModel}")
            KeyValueLine("Android", "${snapshot.androidVersion} (API ${snapshot.androidApiLevel})")
            KeyValueLine(
                stringResource(R.string.diag_label_mock_app),
                stringResource(if (snapshot.isMockAppSelected) R.string.diag_configured else R.string.diag_not_configured),
            )
            KeyValueLine(
                stringResource(R.string.diag_label_permissions),
                if (snapshot.missingPermissions.isEmpty()) {
                    stringResource(R.string.diag_permissions_complete)
                } else {
                    snapshot.missingPermissions.joinToString()
                },
            )
            KeyValueLine(stringResource(R.string.diag_label_checked_at), formatTime(snapshot.generatedAtMillis))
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
                    clipboard?.setPrimaryClip(ClipData.newPlainText(clipLabel, report))
                },
                shape = CircleShape,
                border = BorderStroke(1.dp, GpserColors.BorderGray),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.diag_action_copy_report))
            }
            Button(
                onClick = {
                    haptics.buttonTap()
                    onRefresh()
                },
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.diag_action_recheck))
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
    DiagnosticSectionCard(
        title = stringResource(R.string.diag_fixed_readiness_header, readiness.score),
    ) {
        KeyValueLine(stringResource(R.string.diag_label_state), fixedPointStateLabel(readiness.state))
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
                Text(stringResource(R.string.diag_action_restabilize))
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
        KeyValueLine(name, stringResource(R.string.diag_no_readable_location))
    } else {
        KeyValueLine(
            name,
            "%.5f, %.5f (mock=%s)".format(location.latitude, location.longitude, location.isMock),
        )
    }
}

@Composable
private fun verdictStatusLabel(status: DiagnosticVerdictStatus): String {
    return stringResource(
        when (status) {
            DiagnosticVerdictStatus.Ok -> R.string.diag_verdict_ok
            DiagnosticVerdictStatus.Warning -> R.string.diag_verdict_warning
            DiagnosticVerdictStatus.Blocked -> R.string.diag_verdict_blocked
        },
    )
}

@Composable
private fun fixedPointStateLabel(state: FixedPointReadinessState): String {
    return stringResource(
        when (state) {
            FixedPointReadinessState.IDLE -> R.string.diag_fp_idle
            FixedPointReadinessState.STARTING -> R.string.diag_fp_starting
            FixedPointReadinessState.BURSTING -> R.string.diag_fp_bursting
            FixedPointReadinessState.SETTLING -> R.string.diag_fp_settling
            FixedPointReadinessState.READY -> R.string.diag_fp_ready
            FixedPointReadinessState.DEGRADED -> R.string.diag_fp_degraded
            FixedPointReadinessState.BLOCKED -> R.string.diag_fp_blocked
            FixedPointReadinessState.STOPPED -> R.string.diag_fp_stopped
        },
    )
}

@Composable
private fun movementModeLabel(mode: MovementMode): String {
    return stringResource(
        when (mode) {
            MovementMode.FIXED -> R.string.diag_mode_fixed
            MovementMode.RANDOM_WALK -> R.string.diag_mode_random_walk
            MovementMode.POINT_TO_POINT_NAV -> R.string.diag_mode_point_to_point
            MovementMode.CUSTOM_ROUTE -> R.string.diag_mode_custom_route
        },
    )
}

@Composable
private fun restorationStateLabel(state: RestorationState): String {
    return stringResource(
        when (state) {
            RestorationState.NOT_REQUESTED -> R.string.diag_restore_not_requested
            RestorationState.CLEANING -> R.string.diag_restore_cleaning
            RestorationState.RESTORED -> R.string.diag_restore_restored
            RestorationState.ATTENTION_REQUIRED -> R.string.diag_restore_attention
        },
    )
}

private fun formatTime(timeMillis: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timeMillis))
}
