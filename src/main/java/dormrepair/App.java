package dormrepair;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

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
            frame.onSubmit((resident, draft) -> JOptionPane.showMessageDialog(frame,
                    "已收集報修表單資料。下一階段接上驗證與保存。", "報修表單", JOptionPane.INFORMATION_MESSAGE));
            frame.setVisible(true);
        });
    }
}
