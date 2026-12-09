package dormrepair;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

public final class App {
    private App() {
    }

    public static void main(String[] args) {
        if (args.length > 0 && "--seed-only".equals(args[0])) {
            try {
                RepairStore store = new RepairStore(dataDirectory());
                store.seedDemoRequestsIfEmpty();
                return;
            } catch (Exception exception) {
                exception.printStackTrace();
                System.exit(1);
                return;
            }
        }
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // The standard Swing look and feel remains usable on every JDK.
            }
            configureTypography();
            try {
                RepairStore store = new RepairStore(dataDirectory());
                store.seedDemoRequestsIfEmpty();
                RepairFrame frame = new RepairFrame();
                frame.onSubmit((resident, draft) -> submit(frame, store, resident, draft));
                frame.enableQueries(store);
                frame.setVisible(true);
            } catch (Exception exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(null, "無法啟動報修系統，請確認資料目錄可讀寫。\n"
                        + exception.getMessage(), "啟動失敗", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static void configureTypography() {
        try {
            Set<String> available = Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames());
            String family = Font.SANS_SERIF;
            for (String candidate : Arrays.asList("Microsoft JhengHei UI", "Microsoft JhengHei",
                    "PingFang TC", "Noto Sans CJK TC")) {
                if (available.contains(candidate)) {
                    family = candidate;
                    break;
                }
            }
            FontUIResource plain = new FontUIResource(new Font(family, Font.PLAIN, 14));
            FontUIResource bold = new FontUIResource(plain.deriveFont(Font.BOLD, 14f));
            for (String key : new String[] {"Label.font", "Button.font", "ComboBox.font",
                    "TextField.font", "TextArea.font", "Table.font", "List.font",
                    "ToolTip.font", "OptionPane.messageFont", "OptionPane.buttonFont"}) {
                UIManager.put(key, plain);
            }
            for (String key : new String[] {"TableHeader.font", "TabbedPane.font", "TitledBorder.font"}) {
                UIManager.put(key, bold);
            }
        } catch (Exception ignored) {
            // Headless or restricted environments keep default Swing fonts.
        }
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
                return resident.submitRepairRequest(store, draft);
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
                    frame.showSaved(saved);
                }
            }
        }.execute();
    }
}
