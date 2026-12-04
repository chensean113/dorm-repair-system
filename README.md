# 宿舍設備報修系統

Java 17／Swing 單機專題，核心用例為 UC01 Submit Repair Request；UC03 Query Personal Repair Records 為支援查詢。

目前已完成表單與資料驗證：必填欄位、本人房間／棟別資格、照片實際格式與 5 MB 容量檢查。照片單選，取消重選保留原照片，移除只清除目前選擇。後續加入 SQLite 保存、個人清單與明細。

## 開發環境

- JDK 17 以上（編譯目標為 Java 17）
- 使用專案附帶的 Maven Wrapper；首次建置需連網下載 Maven 與相依套件。

Windows：

```powershell
.\mvnw.cmd verify
java -jar target\dorm-repair-system.jar
```

測試身分供單機展示切換，代表已完成外部驗證的住宿生；不是正式登入功能。派工、維修回報、修復驗收及通知保留為規劃功能。
