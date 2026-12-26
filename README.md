# GPSer

GPSer 是一款免 Root 的 Android 模擬定位 App，以**真人點到點連續移動**為核心，採用 Material 3 `1.5.0`（Expressive）與 Apple 風格極簡灰階設計。透過 Android 官方 Mock Location 機制，將 WGS84 座標穩定注入系統標準定位鏈路（GPS、Network 與 Google Play services Fused Location Provider）。

## 功能特色

- **滿版可縮放地圖**：仿 Google Maps 的 Edge-to-Edge OpenStreetMap 全螢幕操作體驗，支援雙指縮放、拖曳、點擊選點與快速縮放按鈕。
- **真人連續移動語意**：
  - **點到點導航**：搜尋地點、選擇常用地點或點擊地圖，自動以目前停留位置為起點透過 OSRM 規劃路線，支援步行、騎車與開車速度模擬。
  - **抵達／停止即固定**：導航抵達終點、隨機步行到邊界、搖桿放開或按下「停在此處」，皆會把固定定位鎖定在當下位置，下一次移動自動從該點出發。
  - **自訂路線與隨機步行**：可直接在主地圖標記多點路線（支援貼齊道路與儲存路線），或以目前位置為中心設定半徑進行隨機步行。
  - **直接跳躍二次確認**：模擬執行中若要瞬間移動到其他地點，需經過二次確認並顯示直線距離，避免誤觸。
- **跨 App 懸浮搖桿**：授權「顯示在其他應用程式上層」後，可在任何 App 上方透過 360° 類比搖桿即時控制移動方向、切換速度檔位與一鍵縮小成迷你圓球。
- **搜尋紀錄與常用地點**：搜尋框支援地名搜尋（Nominatim / Photon）與直接輸入經緯度，自動儲存最近搜尋紀錄（支援單筆刪除與全部清除）與常用地點收藏，亦可從其他地圖 App 分享 `geo:` 連結或座標網址匯入。
- **背景省電最佳化**：
  - 自適應注入頻率：啟動與跳躍時短暫快速鎖定（`150ms` × 12 次），移動中維持 `900ms` 流暢更新，固定停留穩定期自動降頻至 `2500ms`，偵測到真實定位覆蓋時再自動加速恢復。
  - 僅在主動移動時啟用限時 `PARTIAL_WAKE_LOCK`，固定停留、暫停或停止後立即釋放。
  - 節流前景通知更新與穩定期 provider 覆蓋抽檢，降低背景喚醒耗電。
- **定位診斷**：內建系統權限檢查、GPS / Network / Fused 通道狀態、固定點穩定度評分與可複製的文字診斷報告。

## 使用前準備

1. 開啟 Android 開發人員選項，將「模擬位置應用程式」指定為 **GPSer**。
2. 開啟系統定位服務，並授予 GPSer **精確位置**權限。
3. （選用）若需使用跨 App 懸浮搖桿，開啟「顯示在其他應用程式上層」權限；長時間背景導航建議將電池最佳化設為不受限制。

## 架構與技術棧

- **UI**：Jetpack Compose + Material 3 `1.5.0`（Expressive）+ OpenStreetMap（`osmdroid`）
- **資料持久化**：Room Database（常用地點、搜尋紀錄、已儲存路線）+ Jetpack DataStore
- **定位引擎**：
  - `LocationSimulationEngine`：統一產生含自然停留漂移、速度、方位角、精度與單調時間戳記的 `LocationSample`
  - `CompositeLocationInjector`：同步注入 `AndroidLocationInjector`（GPS / Network）與 `FusedLocationInjector`（Fused）
  - `MockLocationService`（前景定位服務）＋ `FloatingJoystickService`（懸浮搖桿 Overlay）

## 建置需求與指令

- **Application ID**：`com.gpser`
- **Gradle**：`9.3.1` / **AGP**：`9.1.1` / **JDK**：17+
- **SDK**：`minSdk 29`（Android 10）、`targetSdk 35`、`compileSdk 37`

```bash
# 執行單元測試
./gradlew testDebugUnitTest

# 建置 Debug APK
./gradlew assembleDebug
```

## 說明與邊界

GPSer 僅使用 Android 官方標準模擬定位 API（`LocationManager` Test Provider 與 `FusedLocationProviderClient.setMockLocation`），不需 Root，也不會隱藏系統 `isMock` 標記或修改其他應用程式。
