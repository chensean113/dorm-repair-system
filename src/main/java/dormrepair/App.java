package dormrepair;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.SwingWorker;
import java.util.concurrent.ExecutionException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class App {
    private App() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // The standard Swing look and feel remains usable on every JDK.
            }
            try {
                RepairStore store = new RepairStore(dataDirectory());
                RepairFrame frame = new RepairFrame();
                frame.onSubmit((resident, draft) -> submit(frame, store, resident, draft));
                frame.setVisible(true);
            } catch (Exception exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(null, "無法啟動報修系統，請確認資料目錄可讀寫。\n"
                        + exception.getMessage(), "啟動失敗", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static Path dataDirectory() throws Exception {
        String configured = System.getProperty("dormrepair.dataDir");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        Path code = Path.of(App.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path directory = Files.isDirectory(code) ? code : code.getParent();
        if (directory.endsWith(Path.of("target", "classes"))) {
            directory = directory.getParent().getParent();
        } else if (directory.getFileName().toString().equals("target")) {
            directory = directory.getParent();
        }
        return directory.resolve("data");
    }

    private static void submit(RepairFrame frame, RepairStore store, Resident resident, RepairDraft draft) {
        frame.setBusy(true);
        new SwingWorker<RepairRequest, Void>() {
            @Override
            protected RepairRequest doInBackground() throws Exception {
                return store.submit(resident.studentId(), draft);
            }

            @Override
            protected void done() {
                RepairRequest saved = null;
                try {
                    saved = get();
                } catch (ExecutionException exception) {
                    if (exception.getCause() instanceof ValidationException invalid) {
                        frame.showValidationErrors(invalid.errors());
                    } else {
                        exception.getCause().printStackTrace();
                        frame.showSaveError("保存失敗，本次申請未完成；請確認資料目錄可寫入後重試。");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    frame.showSaveError("作業已中斷，請重新提交。");
                } finally {
                    frame.setBusy(false);
                }
                if (saved != null) {
                    frame.resetForm();
                    JOptionPane.showMessageDialog(frame,
                            "報修申請已保存。\n編號：" + saved.requestId() + "\n狀態：" + saved.status()
                                    + "\n建立時間：" + saved.createdAt() + "\n位置："
                                    + saved.building() + "／" + saved.location() + "\n設備："
                                    + saved.equipment() + "\n故障說明：" + saved.description(),
                            "提交成功", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        }.execute();
    }
}
