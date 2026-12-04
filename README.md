# 宿舍設備報修系統

Java 17／Swing 單機專題，核心用例為 UC01 Submit Repair Request；UC03 Query Personal Repair Records 為支援查詢。

目前已完成表單、驗證與 SQLite 保存。成功提交建立 `RYYYYMMDD-NNNN` 編號、建立時間及 `Pending` 狀態。照片採單選，取消重選保留原照片；移除只清除目前選擇。任一保存失敗時回復本次資料並清除本次新增附件，不更動原始照片。後續加入個人清單與明細。

## 開發環境

- JDK 17 以上（編譯目標為 Java 17）
- 使用專案附帶的 Maven Wrapper；首次建置需連網下載 Maven 與相依套件。

Windows：

```powershell
.\mvnw.cmd verify
java -jar target\dorm-repair-system.jar
```

測試身分供單機展示切換，代表已完成外部驗證的住宿生；不是正式登入功能。派工、維修回報、修復驗收及通知保留為規劃功能。

## 資料保存

開發版本預設將資料保存於專案根目錄的 `data/`，不會放進 `target/`，因此重新建置不會清除申請。獨立搬移 JAR 時，資料目錄預設位於 JAR 同一資料夾。

- `data/dorm-repair.db`：住宿生、報修申請、照片資料；照片對報修單具有唯一限制，最多一張。
- `data/photos/`：程式保存的照片副本；資料庫記錄相對路徑。
- 搬移至其他電腦時，須一併搬移 `data/`。來源照片刪除後，已保存副本仍可查閱。
- 可用 `java -Ddormrepair.dataDir=資料目錄 -jar target/dorm-repair-system.jar` 指定展示／測試資料目錄。

建置使用 [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/)，資料庫驅動使用 [Xerial SQLite JDBC](https://github.com/xerial/sqlite-jdbc)。
