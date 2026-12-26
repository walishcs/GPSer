package com.gpser.model

import com.gpser.location.InjectorState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticVerdictStatus {
    Ok,
    Warning,
    Blocked,
}

data class DiagnosticVerdict(
    val status: DiagnosticVerdictStatus,
    val title: String,
    val blockers: List<String>,
    val possibleCauses: List<String>,
    val nextSteps: List<String>,
)

data class ThirdPartyValidationChecklist(
    val appName: String,
    val steps: List<String>,
)

fun DiagnosticSnapshot.toDiagnosticVerdict(): DiagnosticVerdict {
    if (!isMockAppSelected) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Blocked,
            title = "模擬定位未啟用",
            blockers = listOf("開發人員選項中尚未將本 App 設為模擬位置應用程式"),
            possibleCauses = emptyList(),
            nextSteps = listOf("開啟初始設定引導，重新指定模擬位置應用程式", "設定完成後返回本頁重新整理診斷"),
        )
    }

    if (missingPermissions.isNotEmpty()) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Blocked,
            title = "定位權限不完整",
            blockers = listOf("缺少權限：${missingPermissions.joinToString()}"),
            possibleCauses = emptyList(),
            nextSteps = listOf("授予缺少的權限", "回到控制台重新開始模擬"),
        )
    }

    if (injectorOverallState == InjectorState.FAILED) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Blocked,
            title = "定位通道全部失敗",
            blockers = listOf("GPS / Network 與 Fused 皆未維持運作"),
            possibleCauses = injectorStatuses
                .filter { it.state == InjectorState.FAILED }
                .map { "${it.displayName}：${it.lastErrorCode ?: "未知錯誤"}" },
            nextSteps = listOf("確認本 App 仍設為模擬位置應用程式", "停止後重新開始模擬", "重新整理診斷確認通道恢復"),
        )
    }

    if (appState != MockState.Running && appState != MockState.Paused) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Blocked,
            title = "服務未執行",
            blockers = listOf("前景定位模擬服務目前未執行"),
            possibleCauses = emptyList(),
            nextSteps = listOf("先在控制台開始模擬", "若啟動失敗，請確認路線是否已規劃並套用"),
        )
    }

    if (
        injectorOverallState == InjectorState.PARTIAL ||
        injectorOverallState == InjectorState.DEGRADED
    ) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "部分定位通道不可用",
            blockers = emptyList(),
            possibleCauses = injectorStatuses
                .filter { it.state != InjectorState.RUNNING }
                .map { "${it.displayName}：${it.state}${it.lastErrorCode?.let { code -> " / $code" } ?: ""}" },
            nextSteps = listOf("可繼續使用仍在運作的標準定位通道", "重新整理診斷確認異常通道是否恢復"),
        )
    }

    if (fusedMockModePending || fusedLastInjectionPending) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "正在等待 Fused 回呼",
            blockers = emptyList(),
            possibleCauses = listOf("Google Play services 的 setMockMode 或 setMockLocation Task 尚未回傳"),
            nextSteps = listOf("等待 1-2 秒後重新整理診斷", "若長期 pending，請重啟目標 App 或停止後重新開始模擬"),
        )
    }

    if (!fusedAvailable) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "Fused 定位不可用",
            blockers = emptyList(),
            possibleCauses = listOf("裝置缺少 Google Play services 或 Fused client 初始化失敗"),
            nextSteps = listOf("優先以系統 provider 診斷結果判斷", "目標 App 若僅讀取 Fused 定位，可能無法生效"),
        )
    }

    if (fusedLastError != null) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "Fused 注入失敗",
            blockers = emptyList(),
            possibleCauses = listOf(fusedLastError),
            nextSteps = listOf("停止後重新開始模擬", "確認本 App 仍設為模擬位置應用程式", "重新整理目標 App 定位"),
        )
    }

    val latestInjectionTime = latestInjectionTimeMillis()
    if (latestInjectionTime == null) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "尚無成功注入紀錄",
            blockers = emptyList(),
            possibleCauses = listOf("服務剛啟動或注入回呼尚未完成"),
            nextSteps = listOf("等待診斷重新整理", "若仍無紀錄，請停止後重新開始模擬"),
        )
    }

    if (generatedAtMillis - latestInjectionTime > ACTIVE_INJECTION_STALE_MS) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "注入紀錄已過期",
            blockers = emptyList(),
            possibleCauses = listOf("最近一次成功注入已超過 ${ACTIVE_INJECTION_STALE_MS / 1000} 秒"),
            nextSteps = listOf("重新整理診斷", "若仍過期，請停止後重新開始模擬"),
        )
    }

    val freshProviders = freshProviderLocations()
    val overwrite = freshProviders.firstOrNull { !it.isMock }
    if (overwrite != null) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "可能被真實定位覆蓋",
            blockers = emptyList(),
            possibleCauses = listOf("${overwrite.provider} 在最新快取中顯示 mock=false"),
            nextSteps = listOf("關閉目標 App 後重新開啟", "等待本頁診斷重新整理後再驗證目標 App", "必要時關閉系統高精度真實定位再試"),
        )
    }

    val far = freshProviders.firstOrNull { (it.distanceToLastInjectionMeters ?: 0.0) > FAR_FROM_TARGET_METERS }
    if (far != null) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "provider 位置偏離目標",
            blockers = emptyList(),
            possibleCauses = listOf("${far.provider} 距注入目標 ${formatDistance(far.distanceToLastInjectionMeters)}"),
            nextSteps = listOf("等待下一輪注入後重新整理", "停止後重新開始模擬", "確認目標座標是否正確"),
        )
    }

    if (freshProviders.isEmpty()) {
        return DiagnosticVerdict(
            status = DiagnosticVerdictStatus.Warning,
            title = "系統 provider 狀態尚未確認",
            blockers = emptyList(),
            possibleCauses = listOf("GPS / Network 皆無最新 provider 證據，無法確認系統目前回傳的定位"),
            nextSteps = listOf("等待下一輪注入後重新整理診斷", "若仍未確認，請停止後重新開始模擬"),
        )
    }

    val staleCaches = staleProviderLocations()
    return DiagnosticVerdict(
        status = DiagnosticVerdictStatus.Ok,
        title = "系統注入狀態正常",
        blockers = emptyList(),
        possibleCauses = buildList {
            if (staleCaches.isNotEmpty()) {
                add("部分 provider 最近位置為舊快取，不列入真實定位覆蓋判斷")
            }
            add("若第三方 App 仍顯示真實位置，可能是 anti-mock 偵測、App 快取或伺服器端驗證所致")
        },
        nextSteps = listOf("依第三方 App 驗證清單逐項確認", "診斷正常但目標 App 異常時，請強制停止並重開目標 App"),
    )
}

fun DiagnosticSnapshot.toCopyableDiagnosticReport(): String {
    val verdict = toDiagnosticVerdict()
    return buildString {
        appendLine("GPSer 診斷報告")
        appendLine("產生時間：${formatTime(generatedAtMillis)}")
        appendLine("結論：${verdict.title} (${verdict.status})")
        appendLine()
        appendLine("系統環境")
        appendLine("- device: $deviceManufacturer $deviceModel")
        appendLine("- Android: $androidVersion (API $androidApiLevel)")
        appendLine("- appVersion: $appVersionName ($appVersionCode)")
        appendLine("- 模擬位置應用程式：${if (isMockAppSelected) "已設定" else "未設定"}")
        appendLine("- 權限：${if (missingPermissions.isEmpty()) "完整" else missingPermissions.joinToString()}")
        appendLine("- GPS：${if (gpsEnabled) "開啟" else "關閉"}")
        appendLine("- Network：${if (networkEnabled) "開啟" else "關閉"}")
        appendLine()
        appendLine("服務狀態")
        appendLine("- appState: $appState")
        appendLine("- restorationState: $restorationState")
        appendLine("- movementMode: $movementMode")
        appendLine("- movementState: $movementState")
        appendLine("- routeMode: ${routeMode ?: "-"}")
        appendLine("- routeProgress: ${routeProgressPercent?.let { "${"%.1f".format(it)}%" } ?: "-"}")
        appendLine()
        appendLine("注入狀態")
        appendLine("- injectorOverall: $injectorOverallState")
        appendLine("- injectorChannels: active=$injectorActiveCount, failed=$injectorFailedCount")
        appendLine("- injectorWarning: ${injectorWarning ?: "-"}")
        injectorStatuses.forEach { status ->
            appendLine(
                "- ${status.displayName}: ${status.state}, lastSuccess=${status.lastSuccessAtMillis?.let(::formatTime) ?: "-"}, " +
                    "lastFailure=${status.lastFailureAtMillis?.let(::formatTime) ?: "-"}, errorCode=${status.lastErrorCode ?: "-"}",
            )
        }
        appendLine("- lastInjection: ${lastInjection?.let { "${it.provider} ${it.latitude},${it.longitude} @ ${formatTime(it.timeMillis)}" } ?: "-"}")
        appendLine("- fusedAvailable: $fusedAvailable")
        appendLine("- fusedMockModeEnabled: $fusedMockModeEnabled")
        appendLine("- fusedMockModePending: $fusedMockModePending")
        appendLine("- fusedLastInjectionPending: $fusedLastInjectionPending")
        appendLine("- fusedLastInjectionTime: ${fusedLastInjectionTimeMillis?.let(::formatTime) ?: "-"}")
        appendLine("- fusedLastSuccessful: ${formatCoordinate(fusedLastSuccessfulLatitude, fusedLastSuccessfulLongitude)}")
        appendLine("- fusedLastError: ${fusedLastError ?: "-"}")
        appendLine()
        appendProvider("gps", gpsLastKnown)
        appendProvider("network", networkLastKnown)
        appendLine()
        appendList("阻斷項目", verdict.blockers)
        appendList("可能原因", verdict.possibleCauses)
        appendList("建議步驟", verdict.nextSteps)
    }.trimEnd()
}

fun thirdPartyValidationChecklists(): List<ThirdPartyValidationChecklist> {
    val sharedSteps = listOf(
        "先啟動模擬定位，等待本頁診斷更新為正常或顯示明確錯誤",
        "強制停止並重新開啟目標 App，或在目標 App 內手動重新定位",
        "比對目標 App 顯示位置與本頁注入目標座標",
        "若本頁正常但目標 App 仍顯示真實位置，優先判斷為 anti-mock、快取或伺服器端驗證",
    )
    return listOf(
        ThirdPartyValidationChecklist("Google Maps", sharedSteps),
        ThirdPartyValidationChecklist("LINE 位置分享", sharedSteps),
        ThirdPartyValidationChecklist("其他標準定位 App", sharedSteps),
    )
}

fun DiagnosticSnapshot.realLocationOverwriteSummary(): String {
    val recovery = lastInjection?.recoveryStatus
    if (!recovery.isNullOrBlank()) {
        return "偵測到可能被真實定位覆蓋：$recovery"
    }
    val freshNonMock = freshProviderLocations().firstOrNull { !it.isMock }
    if (freshNonMock != null) {
        return "偵測到 ${freshNonMock.provider} 最新位置 mock=false，可能被真實定位覆蓋"
    }
    val freshFar = freshProviderLocations().firstOrNull { (it.distanceToLastInjectionMeters ?: 0.0) > FAR_FROM_TARGET_METERS }
    if (freshFar != null) {
        return "偵測到 ${freshFar.provider} 最新位置距注入目標過遠，可能被真實定位覆蓋"
    }
    val stale = staleProviderLocations().firstOrNull()
    if (stale != null) {
        return "${stale.provider} 最近位置為舊快取，暫不判定為真實定位覆蓋"
    }
    return "若目標 App 仍顯示真實位置，可能是讀取了其他定位來源或經由伺服器端驗證"
}

private fun DiagnosticSnapshot.latestInjectionTimeMillis(): Long? {
    return listOfNotNull(lastInjection?.timeMillis, fusedLastInjectionTimeMillis).maxOrNull()
}

private fun DiagnosticSnapshot.freshProviderLocations(): List<DiagnosticLocation> {
    return providerLocations().filter { it.isFreshEnough(this) }
}

private fun DiagnosticSnapshot.staleProviderLocations(): List<DiagnosticLocation> {
    return providerLocations().filterNot { it.isFreshEnough(this) }
}

private fun DiagnosticSnapshot.providerLocations(): List<DiagnosticLocation> {
    return listOfNotNull(gpsLastKnown, networkLastKnown)
}

private fun DiagnosticLocation.isFreshEnough(snapshot: DiagnosticSnapshot): Boolean {
    if (timeMillis <= 0L) {
        return false
    }
    if (snapshot.generatedAtMillis - timeMillis <= PROVIDER_CACHE_FRESH_MS) {
        return true
    }
    val latestInjection = snapshot.latestInjectionTimeMillis() ?: return false
    return timeMillis >= latestInjection - PROVIDER_INJECTION_GRACE_MS
}

private fun StringBuilder.appendProvider(label: String, location: DiagnosticLocation?) {
    appendLine("$label provider")
    if (location == null) {
        appendLine("- 無可讀取位置")
        return
    }
    appendLine("- provider: ${location.provider}")
    appendLine("- coordinate: ${location.latitude},${location.longitude}")
    appendLine("- time: ${formatTime(location.timeMillis)}")
    appendLine("- mock: ${location.isMock}")
    appendLine("- distanceToInjection: ${formatDistance(location.distanceToLastInjectionMeters)}")
}

private fun StringBuilder.appendList(title: String, values: List<String>) {
    appendLine("$title：")
    if (values.isEmpty()) {
        appendLine("- 無")
    } else {
        values.forEach { appendLine("- $it") }
    }
}

private fun formatCoordinate(lat: Double?, lng: Double?): String {
    return if (lat == null || lng == null) "-" else "$lat,$lng"
}

private fun formatDistance(value: Double?): String {
    return value?.let { "${"%.1f".format(it)} 公尺" } ?: "-"
}

private fun formatTime(timeMillis: Long): String {
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(timeMillis))
}

private const val PROVIDER_CACHE_FRESH_MS = 15_000L
private const val PROVIDER_INJECTION_GRACE_MS = 2_000L
private const val ACTIVE_INJECTION_STALE_MS = 20_000L
private const val FAR_FROM_TARGET_METERS = 75.0
