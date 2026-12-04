# 宿舍設備報修系統

Java 17／Swing 單機專題，核心用例為 UC01 Submit Repair Request；UC03 Query Personal Repair Records 為支援查詢。

目前階段：預設測試住宿生、多棟宿舍位置清單、報修表單及選填照片操作。後續依序加入驗證、SQLite 保存、個人清單與明細。

## 開發環境

- JDK 17 以上（編譯目標為 Java 17）
- 使用專案附帶的 Maven Wrapper；首次建置需連網下載 Maven 與相依套件。

Windows：

```powershell
.\mvnw.cmd verify
java -jar target\dorm-repair-system.jar
```

測試身分供單機展示切換，代表已完成外部驗證的住宿生；不是正式登入功能。派工、維修回報、修復驗收及通知保留為規劃功能。
