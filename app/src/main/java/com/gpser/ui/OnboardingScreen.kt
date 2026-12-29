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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gpser.R
import com.gpser.health.HealthConnectAvailability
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
    healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.NOT_SUPPORTED,
    isHealthConnectGranted: Boolean = false,
    onOpenDeveloperOptions: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenHealthConnectPermissions: () -> Unit = {},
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
                    Text(
                        stringResource(
                            if (locationPermissionsReady) {
                                R.string.onboarding_cta_start
                            } else {
                                R.string.onboarding_cta_grant_location
                            },
                        ),
                    )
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
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.onboarding_subtitle),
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
                    contentDescription = stringResource(R.string.cd_recheck),
                    tint = GpserColors.InkBlack,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        SectionLabel(stringResource(R.string.onboarding_section_required))

        SetupItemCard(
            title = stringResource(R.string.onboarding_mock_app_title),
            detail = stringResource(
                if (isMockAppSelected) {
                    R.string.onboarding_mock_app_ready
                } else {
                    R.string.onboarding_mock_app_pending
                },
            ),
            ready = isMockAppSelected,
            actionLabel = stringResource(R.string.onboarding_mock_app_action),
            onAction = onOpenDeveloperOptions,
        )

        SetupItemCard(
            title = stringResource(R.string.onboarding_location_title),
            detail = stringResource(
                if (isSystemLocationEnabled) {
                    R.string.onboarding_location_ready
                } else {
                    R.string.onboarding_location_pending
                },
            ),
            ready = isSystemLocationEnabled,
            actionLabel = stringResource(R.string.onboarding_location_action),
            onAction = onOpenLocationSettings,
        )

        SetupItemCard(
            title = stringResource(R.string.onboarding_permission_title),
            detail = stringResource(
                if (locationPermissionsReady) {
                    R.string.onboarding_permission_ready
                } else {
                    R.string.onboarding_permission_pending
                },
            ),
            ready = locationPermissionsReady,
            actionLabel = stringResource(R.string.onboarding_permission_action),
            onAction = onOpenAppSettings,
        )

        Spacer(modifier = Modifier.height(4.dp))

        SectionLabel(stringResource(R.string.onboarding_section_optional))

        SetupItemCard(
            title = stringResource(R.string.onboarding_overlay_title),
            detail = stringResource(
                if (canDrawOverlays) {
                    R.string.onboarding_overlay_ready
                } else {
                    R.string.onboarding_overlay_pending
                },
            ),
            ready = canDrawOverlays,
            actionLabel = stringResource(R.string.onboarding_overlay_action),
            onAction = onOpenOverlaySettings,
        )

        SetupItemCard(
            title = stringResource(R.string.onboarding_health_title),
            detail = stringResource(
                when {
                    healthConnectAvailability == HealthConnectAvailability.NOT_SUPPORTED ->
                        R.string.onboarding_health_unsupported
                    healthConnectAvailability == HealthConnectAvailability.UPDATE_REQUIRED ->
                        R.string.onboarding_health_install
                    isHealthConnectGranted ->
                        R.string.onboarding_health_ready
                    else ->
                        R.string.onboarding_health_pending
                },
            ),
            ready = isHealthConnectGranted,
            actionLabel = stringResource(
                if (healthConnectAvailability == HealthConnectAvailability.UPDATE_REQUIRED) {
                    R.string.onboarding_health_action_install
                } else {
                    R.string.onboarding_health_action
                },
            ),
            showAction = healthConnectAvailability != HealthConnectAvailability.NOT_SUPPORTED,
            onAction = onOpenHealthConnectPermissions,
        )

        SetupItemCard(
            title = stringResource(R.string.onboarding_notification_title),
            detail = stringResource(
                if (areNotificationsEnabled) {
                    R.string.onboarding_notification_ready
                } else {
                    R.string.onboarding_notification_pending
                },
            ),
            ready = areNotificationsEnabled,
            actionLabel = stringResource(R.string.onboarding_notification_action),
            onAction = onOpenNotificationSettings,
        )

        SetupItemCard(
            title = stringResource(R.string.onboarding_battery_title),
            detail = stringResource(
                if (isIgnoringBatteryOptimizations) {
                    R.string.onboarding_battery_ready
                } else {
                    R.string.onboarding_battery_pending
                },
            ),
            ready = isIgnoringBatteryOptimizations,
            actionLabel = stringResource(R.string.onboarding_battery_action),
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
    showAction: Boolean = true,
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
                            contentDescription = stringResource(R.string.cd_completed),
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
            if (!ready && showAction) {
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
