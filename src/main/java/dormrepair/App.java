package dormrepair;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.SwingWorker;
import java.util.concurrent.ExecutionException;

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
            RepairFrame frame = new RepairFrame();
            frame.onSubmit((resident, draft) -> validate(frame, resident, draft));
            frame.setVisible(true);
        });
    }

    private static void validate(RepairFrame frame, Resident resident, RepairDraft draft) {
        frame.setBusy(true);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws ValidationException {
                RepairValidator.validate(resident, draft);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    JOptionPane.showMessageDialog(frame, "資料驗證通過。下一階段接上申請保存。",
                            "驗證結果", JOptionPane.INFORMATION_MESSAGE);
                } catch (ExecutionException exception) {
                    if (exception.getCause() instanceof ValidationException invalid) {
                        frame.showValidationErrors(invalid.errors());
                    } else {
                        exception.getCause().printStackTrace();
                        frame.showSaveError("無法驗證資料，請檢查照片是否仍可讀取。");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    frame.showSaveError("作業已中斷，請重新提交。");
                } finally {
                    frame.setBusy(false);
                }
            }
        }.execute();
    }
}
