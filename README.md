# 宿舍設備報修系統

Java 17／Swing 單機專題，核心用例為 UC01 Submit Repair Request；UC03 Query Personal Repair Records 為支援查詢。

已實作：

- UC01：報修表單、必填／位置資格／照片驗證、編號與建立時間、SQLite 保存、提交結果與新建申請明細。
- UC03：本人新舊報修清單、選取案件後查閱明細及照片；查詢不修改案件或推進狀態。
- 照片採單選，取消重選保留原照片，重選取代、移除只清除目前選擇，並提供即時縮圖預覽與清空重填；不更動來源檔案。
- 任一保存失敗時回復本次資料並清除本次新增附件，不顯示成功。

## 開發環境

- JDK 17 以上（編譯目標為 Java 17）
- 使用專案附帶的 Maven Wrapper；首次建置需連網下載 Maven 與相依套件。

Windows：

```powershell
# 若 PATH 尚未指向 JDK，先將 JAVA_HOME 設為你的 JDK 17 安裝目錄。
# $env:JAVA_HOME = 'C:\path\to\jdk-17'
.\mvnw.cmd verify
.\run.cmd
```

也可直接執行 `java -jar target/dorm-repair-system.jar`。JAR 已包含 SQLite JDBC，不必另外安裝資料庫伺服器。

macOS／Linux：`./mvnw verify`，再執行 `java -jar target/dorm-repair-system.jar`。

測試身分供單機展示切換，代表已完成外部驗證的住宿生；不是正式登入功能。派工、維修回報、修復驗收及通知保留為規劃功能。

## 操作方式

1. 選擇「預設測試住宿生」：甲住 A 棟 301、乙住 B 棟 301、丙住 A 棟 302。
2. 「新增報修」填寫位置、設備與故障說明，照片選填。房間只能報修自己的房間，公共區域只能報修本人棟別。
3. 提交成功後顯示編號、建立時間及 `Pending`，可以立即查看新建申請明細。
4. 「我的報修紀錄」顯示本人案件；雙擊任一列或選取後按「查看明細」，有照片時可按「查看照片」。
5. 關閉程式後重新啟動，申請及已保存照片仍可查閱。

棟別與位置清單包含其他房間及棟別，方便展示資格不符的錯誤處理；這些選項仍會在提交時被檢查。

## 測試

`mvnw.cmd verify` 執行驗證與 SQLite 整合測試，測試資料使用臨時目錄，不會修改展示用 `data/`。

涵蓋必填與位置資格、真實圖片格式、5 MB 容量邊界、中文與引號保存、建立時間、重開、8 筆並行提交不重號、四碼編號上限、本人清單／明細／照片歸屬、相對路徑搬移，以及照片寫入／資料庫寫入失敗時的整筆回復。

實作流程與介面操作對齊報告 REQ1–REQ2、活動圖、UCD、CRC、Class Diagram、Sequence Diagram、State Chart Diagram 及 AC-01～AC-10。

## UML 領域模型與程式碼對照

| UML 類別／角色 | Java 類別 | 對應方法與責任 |
| --- | --- | --- |
| `Resident` | `dormrepair.Resident` | `getResidenceInfo`、`isEligibleLocation`、`submitRepairRequest`、`queryPersonalRecords`、`viewRequestDetails` |
| `RepairRequest` | `dormrepair.RepairRequest` | `getPredefinedLocations`、`validateSubmission`、`generateRequestNumber`、`createRequest`、`saveRequest`、`verifyOwnership`、`getPersonalRequests`、`getRequestDetails` |
| `RepairPhoto` | `dormrepair.RepairPhoto` | `attachPhoto`、`copyToStorage`、`savePhotoRecord`、`getStorageReference`、`resolveStoragePath` |
| `RequestStatus` | `dormrepair.RequestStatus` | `PENDING`、`ASSIGNED`、`IN_PROGRESS`、`PENDING_CONFIRMATION`、`COMPLETED` |
| `form: RepairRequestForm «boundary»` | `dormrepair.RepairFrame` | Swing 報修申請、即時照片預覽、個人清單與明細視窗 |
| 分層支援類別 | `RepairValidator` / `PhotoFiles` / `RepairStore` | 驗證規則、圖片解碼縮圖與 SQLite 交易儲存 |

註：Java 17 實作依語言慣例對應分析模型概念型別：`DateTime` 對應 `LocalDateTime`、可能無結果之查詢（如 `getRequestDetails`、`viewRequestDetails`）回傳 `Optional<RepairRequest>`、表單多欄輸入封裝為 `RepairDraft`、`RepairPhoto` 採不可變 `record` 工廠方法回傳新實例；實際提交由 `Resident.submitRepairRequest` 經 `RepairRequest.saveRequest` 協調委派給 `RepairStore` 執行 SQLite 交易與失敗回復。

## 資料保存

開發版本預設將資料保存於專案根目錄的 `data/`，不會放進 `target/`，因此重新建置不會清除申請。獨立搬移 JAR 時，資料目錄預設位於 JAR 同一資料夾。

- `data/dorm-repair.db`：住宿生、報修申請、照片資料；照片對報修單具有唯一限制，最多一張。
- `data/photos/`：程式保存的照片副本；資料庫記錄相對路徑。
- **預設展示資料**：首次啟動且資料庫尚無報修申請時，程式會自動建立 3 筆範例資料供開機展示（`R001` 含 1 筆附面板照片的 `Pending` 申請與 1 筆 `In Progress` 公共區域申請；`R002` 含 1 筆 `Assigned` 申請供身分隔離驗證；`R003` 無紀錄供空清單展示）。
- 搬移至其他電腦時，須一併搬移 `data/`。來源照片刪除後，已保存副本仍可查閱。
- 可用 `java -Ddormrepair.dataDir=資料目錄 -jar target/dorm-repair-system.jar` 指定展示／測試資料目錄。

建置使用 [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/)，資料庫驅動使用 [Xerial SQLite JDBC](https://github.com/xerial/sqlite-jdbc)。
