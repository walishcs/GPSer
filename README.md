<div align="center">
  <img src="docs/icon.svg" width="96" height="96" alt="GPSer Icon" />
  <h1>GPSer</h1>
  <p><strong>免 Root 的 Android 真人連續移動定位模擬器</strong></p>
  <p>仿 Google Maps 滿版操作 · Apple 灰階極簡美學 · Material 3 Expressive · 跨 App 懸浮搖桿</p>

  <p>
    <a href="https://github.com/walishcs/GPSer/releases/latest">
      <img src="https://img.shields.io/badge/Release-26.12.7-1C1C1E?style=for-the-badge" alt="Release 26.12.7" />
    </a>
    <img src="https://img.shields.io/badge/Android-10%2B%20(API%2029)-3A3A3C?style=for-the-badge&logo=android&logoColor=white" alt="Android 10+" />
    <img src="https://img.shields.io/badge/Material%203-1.5.0%20Expressive-6E6E73?style=for-the-badge" alt="Material 3 1.5.0 Expressive" />
    <img src="https://img.shields.io/badge/Kotlin-2.2-1C1C1E?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  </p>

  <p>
    <strong>繁體中文</strong> · <a href="README.en.md">English</a>
  </p>

  <p>
    <a href="https://github.com/walishcs/GPSer/releases/latest">下載最新 APK</a> ·
    <a href="#畫面預覽">畫面預覽</a> ·
    <a href="#快速上手">快速上手</a> ·
    <a href="#背景省電最佳化">省電機制</a> ·
    <a href="#建置與開發">自行建置</a>
  </p>
</div>

---

## 畫面預覽

<div align="center">
  <table>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/02-home-map.png" width="220" alt="滿版地圖主頁" />
        <br />
        <sub><strong>滿版可縮放地圖</strong><br />浮動搜尋列、快捷晶片與單層停留狀態條</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/03-route-slider.png" width="220" alt="點到點路線與 5 段速度滑桿" />
        <br />
        <sub><strong>點到點路線與 5 段速度滑桿</strong><br />步行、單車、機車、開車與 150 km/h 極速</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/05-navigating.png" width="220" alt="導航移動中" />
        <br />
        <sub><strong>真人連續移動</strong><br />Expressive 波浪進度條、即時時速與停在此處</sub>
      </td>
    </tr>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/04-jump-confirm.png" width="220" alt="直接跳躍二次確認" />
        <br />
        <sub><strong>直接跳躍二次確認</strong><br />顯示直線距離，防止模擬中誤觸瞬移</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/06-floating-joystick.png" width="220" alt="跨 App 懸浮搖桿" />
        <br />
        <sub><strong>跨 App 懸浮搖桿</strong><br />360° 類比控制、五段速度切換與觸覺回饋</sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/01-setup.png" width="220" alt="系統權限設定引導" />
        <br />
        <sub><strong>一站式權限檢查</strong><br />模擬位置、精確定位、懸浮窗與省電設定</sub>
      </td>
    </tr>
  </table>
</div>

---

## 核心特色

- **自然連續移動**：每次點到點導航、自訂路線、隨機步行或搖桿移動結束後，系統會自動停在當下位置；下一次移動直接從該點出發，不跳回原起點。
- **5 段速度滑桿與 Android Haptics 觸覺回饋**：直覺滑桿一鍵切換五段速度，導航移動中途也能將底部卡片向上拉即時變速；並依 Material Design Android Haptics 原則區分滑桿刻度（`SEGMENT_TICK`）、開關切換（`TOGGLE_ON` / `TOGGLE_OFF`）、一般按鈕（`CONTEXT_CLICK`）與主操作確認（`CONFIRM`），完整遵守系統觸覺設定：

| 檔位 | 平均時速 | 模擬範圍 | 適用情境 |
| --- | :---: | :---: | --- |
| **步行** | 約 `6 km/h` | `4.7 – 7.2 km/h` | 日常散步、近距離移動 |
| **單車** | 約 `20 km/h` | `16 – 24 km/h` | 腳踏車通勤、短距離 |
| **機車** | 約 `50 km/h` | `41 – 59 km/h` | 市區代步、中距離移動 |
| **開車** | 約 `80 km/h` | `65 – 95 km/h` | 快速道路、跨區導航 |
| **極速** | 約 `150 km/h` | `130 – 169 km/h` | 跨縣市快速長途移動 |

> [!NOTE]
> 傳聞當速度推到盡頭仍不肯鬆手時，滑桿深處似乎還藏著突破常規上限的隱藏領域……

- **滿版可縮放 OpenStreetMap 地圖**：Edge-to-Edge 全螢幕地圖，支援雙指縮放、拖曳、點擊選點與右側 `+` / `−` 快速縮放；地點搜尋支援地名（Nominatim / Photon）、直接輸入經緯度、`geo:` 分享連結匯入、最近搜尋紀錄與常用地點收藏。
- **跨 App 懸浮搖桿**：在任何 App 上方透過 360° 類比搖桿即時移動，頂部按鈕可循環切換五段速度、自由拖曳位置或縮小成不擋畫面的迷你圓球，推桿、到達外框邊界與放開皆有對應觸覺回饋，放開即固定在當下位置。
- **系統步數同步（Health Connect）**：選用開啟後，當模擬移動實際時速 `≤ 10 km/h`（包含步行導航、隨機步行與慢速懸浮搖桿），會依實際位移自動換算步數並定時批次寫入 Android Health Connect，同時於畫面顯示今日系統總步數與本次寫入步數。
- **安全防呆**：尚未啟動模擬時可直接設定初始起點；模擬執行中選擇「直接跳躍」時一律彈出二次確認視窗；「停在此處」與「關閉模擬（恢復真實 GPS）」清楚分開。
- **系統診斷**：即時檢視 `GPS_PROVIDER`、`NETWORK_PROVIDER` 與 Google Play services `FusedLocationProviderClient` 狀態、固定點穩定度分數與可複製診斷報告。
- **多國語言支援（i18n）**：內建英文、臺語、繁體中文、簡體中文、日本語、한국어、Filipino、Bahasa Indonesia 與 Bahasa Melayu，可跟隨系統或於選單即時切換。

---

## 快速上手

### 步驟 1：安裝與完成系統權限
1. 前往 [Releases](https://github.com/walishcs/GPSer/releases/latest) 下載最新 `GPSer-xx.xx.x.apk` 並安裝（需 Android 10 以上）。
2. 開啟手機 **開發人員選項 → 選取模擬位置應用程式 → GPSer**。
3. 開啟系統定位服務，並授予 GPSer **精確位置** 權限。

> [!TIP]
> **Android 13 以上側載 APK 無法開啟「懸浮搖桿（顯示在其他應用程式上層）」？**
> 這是 Android 針對非商店安裝 APK 的「受限制的設定」保護機制：
> 1. 先在 GPSer 點一次「開啟懸浮窗權限」觸發系統提示。
> 2. 到手機 **設定 → 應用程式 → GPSer**，點右上角 **`⋮` → 允許受限制的設定** 並驗證解鎖。
> 3. 回到 GPSer 即可正常開啟懸浮搖桿。

### 步驟 2：選點與開始移動
1. 首次啟動時，點擊地圖或搜尋框選擇起點並點 **「固定於此」**。
2. 之後點擊地圖、搜尋地點或從「常用地點／最近搜尋」選擇下一個目的地，系統會自動從目前停留點規劃路線。
3. 拖動底部滑桿選擇 **步行／單車／機車／開車／極速**，按下 **「開始導航」**；中途可隨時按 **「暫停」** 或 **「停在此處」** 將定位固定在當下座標。
4. 想完全恢復真實定位時，點底部 **「關閉模擬」** 或右上角選單中的 **「關閉模擬定位」**。

---

## 背景省電最佳化

GPSer 針對長時間背景定位做了多層節電設計，在維持穩定度的同時大幅減少無效喚醒：

| 機制 | 設計方式 | 效果 |
| --- | --- | --- |
| **自適應注入頻率** | 啟動／跳躍瞬間 `150ms` × 12 次快速覆寫快取；移動中 `900ms`；**固定停留穩定期降頻至 `2500ms`** | 相比常駐高頻輪詢減少逾 75% 背景定位 IPC |
| **異常覆蓋即時補救** | 穩定期每 3 次抽檢一次系統 `LastKnownLocation`，偵測到真實定位覆蓋才短暫加速奪回 | 兼顧低耗電與抗覆蓋穩定度 |
| **限時 WakeLock** | 僅在主動移動（導航／隨機步行／推搖桿）時啟用限時 `PARTIAL_WAKE_LOCK`，靜止後立即釋放 | 避免固定停留時阻礙系統休眠 |
| **前景通知節流** | 僅在狀態切換或間隔滿 15 秒才更新通知內容 | 降低 SystemUI 重繪與 CPU 喚醒 |

---

## 技術架構

```text
Jetpack Compose + Material 3 1.5.0 (Expressive) + Full-Screen osmdroid
  └── GpserViewModel (Unified State · Room · DataStore · OSRM · Nominatim/Photon)
        ├── MockLocationService (Foreground Service · Adaptive Power Cadence)
        │     ├── LocationSimulationEngine  -> Unified LocationSample (Drift / Speed / Bearing / Accuracy)
        │     └── CompositeLocationInjector
        │           ├── AndroidLocationInjector (GPS_PROVIDER + NETWORK_PROVIDER)
        │           └── FusedLocationInjector   (FusedLocationProviderClient)
        └── FloatingJoystickService (SYSTEM_ALERT_WINDOW Overlay -> JoystickInputBridge)
```

---

## 建置與開發

- **Application ID**：`com.gpser`
- **版本號規則**：`YY.MM.N`（年份後兩碼 `.` 月份 `.` 該月第 N 次 Release，例如 `26.12.7`）
- **工具鏈**：Gradle `9.3.1` · AGP `9.1.1` · Kotlin `2.2.21` · Compose BOM `2026.12.00` · Material 3 `1.5.0`
- **Android SDK**：`minSdk 29` · `targetSdk 35` · `compileSdk 37`

```bash
# 執行所有單元測試
./gradlew testDebugUnitTest

# 編譯 Debug APK
./gradlew assembleDebug
```

---

## 使用邊界與免責聲明

GPSer 僅使用 Android 官方標準模擬定位 API（`LocationManager` Test Provider 與 `FusedLocationProviderClient.setMockLocation`），不需 Root、不進行 Hook，亦不會隱藏系統 `isMock` 標記或繞過第三方應用程式的安全偵測。本專案僅供開發測試、定位流程驗證與學習用途。
