package dormrepair;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

public final class RepairFrame extends JFrame {
    private final JComboBox<Resident> resident = new JComboBox<>(
            DemoData.residents().toArray(Resident[]::new));
    private final JLabel residence = new JLabel();
    private final JComboBox<String> building = choice(DemoData.buildings(), "請選擇宿舍棟別");
    private final JComboBox<String> location = choice(List.of(), "請選擇房間或公共區域");
    private final JComboBox<String> equipment = choice(DemoData.equipment(), "請選擇故障設備");
    private final JTextArea description = new JTextArea(6, 32);
    private final JButton choosePhoto = new JButton("選擇／更換照片");
    private final JButton removePhoto = new JButton("移除照片");
    private final JLabel photoName = new JLabel("未選擇照片");
    private final JButton submit = new JButton("提交報修申請");
    private final JLabel status = new JLabel("請填寫報修資料，＊為必填欄位。");
    private final JTabbedPane tabs = new JTabbedPane();
    private final DefaultTableModel recordModel = new DefaultTableModel(
            new String[] {"報修編號", "報修位置", "設備", "狀態", "建立時間"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable recordTable = new JTable(recordModel);
    private final JButton refresh = new JButton("重新整理");
    private final JButton viewDetails = new JButton("查看明細");
    private final JLabel recordState = new JLabel("尚未載入報修紀錄。");
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private Path selectedPhoto;
    private BiConsumer<Resident, RepairDraft> submitAction;
    private RepairStore store;
    private long readGeneration;
    private JDialog detailsDialog;
    private JDialog photoDialog;
    private JButton detailPhotoButton;
    private boolean busy;

    public RepairFrame() {
        super("宿舍設備報修系統");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(760, 580));
        setSize(950, 760);
        setLocationRelativeTo(null);

        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JLabel title = new JLabel("宿舍設備報修系統");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        JPanel identity = new JPanel(new GridBagLayout());
        addRow(identity, 0, "預設測試住宿生", resident, resident);
        addRow(identity, 1, "居住資料", residence, residence);
        JPanel header = new JPanel(new BorderLayout(0, 10));
        header.add(title, BorderLayout.NORTH);
        header.add(identity, BorderLayout.CENTER);
        content.add(header, BorderLayout.NORTH);

        resident.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof Resident profile) {
                    setText(profile.name() + "（" + profile.studentId() + "）");
                }
                return this;
            }
        });
        resident.setToolTipText("切換展示用的預設住宿生資料，不是正式登入功能。");
        resident.addActionListener(event -> {
            readGeneration++;
            closeDetails();
            clearRecords();
            resetForm();
            refreshRecords(null);
        });
        building.addActionListener(event -> updateLocations());
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.getAccessibleContext().setAccessibleName("故障說明，必填");

        JPanel form = new JPanel(new GridBagLayout());
        addRow(form, 0, "宿舍棟別＊", building, building);
        addRow(form, 1, "房間／公共區域＊", location, location);
        addRow(form, 2, "故障設備＊", equipment, equipment);
        addRow(form, 3, "故障說明＊", new JScrollPane(description), description);

        JPanel photoButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        photoButtons.add(choosePhoto);
        photoButtons.add(javax.swing.Box.createHorizontalStrut(8));
        photoButtons.add(removePhoto);
        JPanel photoControls = new JPanel(new BorderLayout(0, 8));
        photoControls.add(photoButtons, BorderLayout.NORTH);
        photoControls.add(photoName, BorderLayout.CENTER);
        photoControls.add(new JLabel("選填：JPG／PNG，最多 1 張，檔案大小不超過 5 MB。"),
                BorderLayout.SOUTH);
        addRow(form, 4, "故障照片", photoControls, choosePhoto);

        GridBagConstraints filler = new GridBagConstraints();
        filler.gridx = 0;
        filler.gridy = 5;
        filler.gridwidth = 2;
        filler.weighty = 1;
        form.add(new JPanel(), filler);
        JScrollPane formScroll = new JScrollPane(form);
        formScroll.setBorder(BorderFactory.createEmptyBorder());
        formScroll.getVerticalScrollBar().setUnitIncrement(18);
        JPanel newRequest = new JPanel(new BorderLayout(0, 10));
        newRequest.setBorder(BorderFactory.createEmptyBorder(12, 10, 10, 10));
        newRequest.add(formScroll, BorderLayout.CENTER);
        JPanel formFooter = new JPanel(new BorderLayout(12, 0));
        formFooter.add(new JLabel("＊為必填欄位，照片選填。"), BorderLayout.CENTER);
        formFooter.add(submit, BorderLayout.EAST);
        newRequest.add(formFooter, BorderLayout.SOUTH);
        tabs.addTab("新增報修", newRequest);
        tabs.addTab("我的報修紀錄", recordsPanel());
        tabs.addChangeListener(event -> {
            getRootPane().setDefaultButton(tabs.getSelectedIndex() == 0 ? submit : viewDetails);
            setBusy(busy);
        });
        content.add(tabs, BorderLayout.CENTER);
        content.add(status, BorderLayout.SOUTH);
        setContentPane(content);

        choosePhoto.addActionListener(event -> choosePhoto());
        removePhoto.addActionListener(event -> {
            selectedPhoto = null;
            updatePhotoName();
        });
        submit.addActionListener(event -> {
            if (submitAction != null) {
                submitAction.accept(currentResident(), new RepairDraft(
                        (String) building.getSelectedItem(),
                        (String) location.getSelectedItem(),
                        (String) equipment.getSelectedItem(),
                        description.getText(), selectedPhoto));
            }
        });
        getRootPane().setDefaultButton(submit);
        resetForm();
        setBusy(false);
    }

    public void onSubmit(BiConsumer<Resident, RepairDraft> action) {
        submitAction = Objects.requireNonNull(action);
        setBusy(busy);
    }

    public Resident currentResident() {
        return (Resident) resident.getSelectedItem();
    }

    public void setBusy(boolean value) {
        busy = value;
        for (JComponent control : List.of(resident, building, location, equipment,
                description, choosePhoto, recordTable)) {
            control.setEnabled(!busy);
        }
        removePhoto.setEnabled(!busy && selectedPhoto != null);
        submit.setEnabled(!busy && submitAction != null && currentResident() != null);
        refresh.setEnabled(!busy && store != null && currentResident() != null);
        viewDetails.setEnabled(!busy && store != null && recordTable.getSelectedRow() >= 0);
        if (detailPhotoButton != null) {
            detailPhotoButton.setEnabled(!busy);
        }
        status.setText(busy ? "正在處理，請稍候……" : tabs.getSelectedIndex() == 0
                ? "請填寫報修資料，＊為必填欄位。" : "選取一筆報修紀錄後按「查看明細」。");
    }

    public void showValidationErrors(List<String> errors) {
        if (errors == null || errors.isEmpty()) {
            return;
        }
        JOptionPane.showMessageDialog(this, String.join("\n", errors),
                "請修正報修資料", JOptionPane.WARNING_MESSAGE);
    }

    public void resetForm() {
        Resident profile = currentResident();
        residence.setText(profile == null ? "尚無預設住宿生資料"
                : profile.building() + "／" + profile.roomNumber() + " 房");
        building.setSelectedItem(profile == null ? null : profile.building());
        updateLocations();
        equipment.setSelectedIndex(-1);
        description.setText("");
        selectedPhoto = null;
        updatePhotoName();
    }

    public void showSaveError(String message) {
        JOptionPane.showMessageDialog(this,
                message == null || message.isBlank() ? "保存失敗，本次申請未完成。" : message,
                "無法保存報修申請", JOptionPane.ERROR_MESSAGE);
    }

    public void enableQueries(RepairStore repairStore) {
        store = Objects.requireNonNull(repairStore);
        refreshRecords(null);
    }

    public void showSaved(RepairRequest request) {
        Resident profile = currentResident();
        if (profile == null || !profile.studentId().equals(request.applicant().studentId())) {
            return;
        }
        setBusy(false);
        resetForm();
        String message = "報修申請已保存。\n報修編號：" + request.requestId()
                + "\n狀態：" + request.status() + "\n建立時間："
                + request.createdAt().format(DISPLAY_TIME);
        if (store == null) {
            JOptionPane.showMessageDialog(this, message, "提交成功", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int next = JOptionPane.showOptionDialog(this, message, "提交成功",
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
                new String[] {"查看申請明細", "繼續新增"}, "查看申請明細");
        if (next == 0) {
            tabs.setSelectedIndex(1);
        }
        refreshRecords(next == 0 ? request.requestId() : null);
    }

    private JPanel recordsPanel() {
        recordTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        recordTable.setRowHeight(28);
        recordTable.setFillsViewportHeight(true);
        recordTable.getTableHeader().setReorderingAllowed(false);
        recordTable.getAccessibleContext().setAccessibleName("我的報修紀錄，選取一筆後查看明細");
        int[] widths = {165, 180, 100, 130, 170};
        for (int column = 0; column < widths.length; column++) {
            recordTable.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        recordTable.getSelectionModel().addListSelectionListener(event ->
                viewDetails.setEnabled(!busy && store != null && recordTable.getSelectedRow() >= 0));
        refresh.addActionListener(event -> refreshRecords(null));
        viewDetails.addActionListener(event -> {
            int row = recordTable.getSelectedRow();
            if (row >= 0 && !busy) {
                openDetails((String) recordModel.getValueAt(row, 0));
            }
        });
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        controls.add(refresh);
        controls.add(viewDetails);
        JPanel top = new JPanel(new BorderLayout(12, 0));
        top.add(recordState, BorderLayout.CENTER);
        top.add(controls, BorderLayout.EAST);
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 10, 10, 10));
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(recordTable), BorderLayout.CENTER);
        return panel;
    }

    private void clearRecords() {
        recordTable.clearSelection();
        recordModel.setRowCount(0);
        recordState.setText("尚無已載入紀錄。");
        viewDetails.setEnabled(false);
    }

    private void refreshRecords(String requestToOpen) {
        clearRecords();
        Resident profile = currentResident();
        if (store == null || profile == null) {
            return;
        }
        String residentId = profile.studentId();
        RepairStore activeStore = store;
        readAsync(residentId, () -> activeStore.listOwned(residentId), requests -> {
            for (RepairRequest request : requests) {
                recordModel.addRow(new Object[] {request.requestId(),
                        request.building() + "／" + request.location(), request.equipment(),
                        request.status(), request.createdAt().format(DISPLAY_TIME)});
            }
            recordState.setText(requests.isEmpty() ? "目前尚無報修紀錄。" : "共 " + requests.size() + " 筆本人報修紀錄。");
            if (requestToOpen != null) {
                for (int row = 0; row < recordModel.getRowCount(); row++) {
                    if (requestToOpen.equals(recordModel.getValueAt(row, 0))) {
                        recordTable.setRowSelectionInterval(row, row);
                        break;
                    }
                }
                openDetails(requestToOpen);
            }
        }, "無法載入報修清單");
    }

    private void openDetails(String requestId) {
        Resident profile = currentResident();
        if (store == null || profile == null || busy) {
            return;
        }
        String residentId = profile.studentId();
        RepairStore activeStore = store;
        readAsync(residentId, () -> activeStore.findOwned(residentId, requestId), result -> {
            if (result.isEmpty()) {
                JOptionPane.showMessageDialog(this, "找不到這筆報修紀錄，或不屬於目前住宿生。",
                        "無法查看明細", JOptionPane.WARNING_MESSAGE);
                return;
            }
            showDetails(result.get());
        }, "無法讀取申請明細");
    }

    private void showDetails(RepairRequest request) {
        closeDetails();
        JDialog dialog = new JDialog(this, "申請明細：" + request.requestId(),
                Dialog.ModalityType.APPLICATION_MODAL);
        detailsDialog = dialog;
        JTextArea text = new JTextArea(detailText(request), 18, 55);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setCaretPosition(0);
        text.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        text.getAccessibleContext().setAccessibleName("已保存的報修申請明細");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        if (request.photo() != null) {
            detailPhotoButton = new JButton("查看照片");
            detailPhotoButton.addActionListener(event -> openPhoto(dialog, request));
            buttons.add(detailPhotoButton);
        }
        JButton close = new JButton("關閉");
        close.addActionListener(event -> dialog.dispose());
        buttons.add(close);
        dialog.add(new JScrollPane(text), BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(560, 380));
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private static String detailText(RepairRequest request) {
        String photo = request.photo() == null ? "未附照片"
                : request.photo().fileName() + "\n照片保存時間："
                + request.photo().uploadedAt().format(DISPLAY_TIME);
        return "報修編號：" + request.requestId()
                + "\n申請人：" + request.applicant().name() + "（" + request.applicant().studentId() + "）"
                + "\n居住資料：" + request.applicant().building() + "／" + request.applicant().roomNumber() + " 房"
                + "\n報修位置：" + request.building() + "／" + request.location()
                + "\n故障設備：" + request.equipment()
                + "\n建立時間：" + request.createdAt().format(DISPLAY_TIME)
                + "\n狀態：" + request.status()
                + "\n照片：" + photo
                + "\n\n故障說明：\n" + request.description();
    }

    private void openPhoto(JDialog details, RepairRequest request) {
        Resident profile = currentResident();
        if (store == null || profile == null || busy || !details.isDisplayable()) {
            return;
        }
        String residentId = profile.studentId();
        RepairStore activeStore = store;
        readAsync(residentId,
                () -> PhotoFiles.load(activeStore.photoPath(residentId, request.requestId())),
                photo -> {
                    if (!details.isDisplayable()) {
                        return;
                    }
                    JDialog viewer = new JDialog(details, "故障照片：" + request.photo().fileName(),
                            Dialog.ModalityType.APPLICATION_MODAL);
                    photoDialog = viewer;
                    JLabel image = new JLabel(new ImageIcon(photo.preview()));
                    image.getAccessibleContext().setAccessibleName("故障照片：" + request.photo().fileName());
                    JScrollPane scroll = new JScrollPane(image);
                    scroll.setPreferredSize(new Dimension(Math.max(320, Math.min(930, photo.preview().getWidth() + 24)),
                            Math.max(240, Math.min(620, photo.preview().getHeight() + 24))));
                    JButton close = new JButton("關閉");
                    close.addActionListener(event -> viewer.dispose());
                    JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
                    footer.add(close);
                    viewer.add(scroll, BorderLayout.CENTER);
                    viewer.add(footer, BorderLayout.SOUTH);
                    viewer.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
                    viewer.pack();
                    viewer.setLocationRelativeTo(details);
                    viewer.setVisible(true);
                }, "無法讀取照片");
    }

    private void closeDetails() {
        if (photoDialog != null) {
            photoDialog.dispose();
            photoDialog = null;
        }
        if (detailsDialog != null) {
            detailsDialog.dispose();
            detailsDialog = null;
        }
        detailPhotoButton = null;
    }

    private boolean currentRead(String residentId, long generation) {
        Resident profile = currentResident();
        return generation == readGeneration && profile != null && residentId.equals(profile.studentId());
    }

    private <T> void readAsync(String residentId, Callable<T> read,
            Consumer<T> display, String errorTitle) {
        long generation = ++readGeneration;
        setBusy(true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return read.call();
            }

            @Override
            protected void done() {
                if (!currentRead(residentId, generation)) {
                    return;
                }
                setBusy(false);
                try {
                    display.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showReadError(errorTitle, exception);
                } catch (ExecutionException exception) {
                    showReadError(errorTitle, exception.getCause());
                }
            }
        }.execute();
    }

    private void showReadError(String title, Throwable failure) {
        failure.printStackTrace();
        status.setText(title + "，請稍後重試。");
        String message = failure instanceof java.io.IOException ? failure.getMessage()
                : "讀取資料失敗，請重新整理或重新啟動程式。";
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private void choosePhoto() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("選擇一張故障照片");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("照片（JPG、JPEG、PNG）",
                "jpg", "jpeg", "png"));
        if (selectedPhoto != null) {
            chooser.setSelectedFile(selectedPhoto.toFile());
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selectedPhoto = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
            updatePhotoName();
        }
    }

    private void updateLocations() {
        String selectedBuilding = (String) building.getSelectedItem();
        List<String> choices = selectedBuilding == null ? List.of()
                : DemoData.locations(selectedBuilding);
        location.setModel(new DefaultComboBoxModel<>(choices.toArray(String[]::new)));
        location.setSelectedIndex(-1);
    }

    private void updatePhotoName() {
        photoName.setText(selectedPhoto == null ? "未選擇照片"
                : "已選擇：" + selectedPhoto.getFileName());
        photoName.setToolTipText(selectedPhoto == null ? null : selectedPhoto.toString());
        removePhoto.setEnabled(!busy && selectedPhoto != null);
    }

    private static JComboBox<String> choice(List<String> values, String prompt) {
        JComboBox<String> combo = new JComboBox<>(values.toArray(String[]::new));
        combo.setSelectedIndex(-1);
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setText(value == null ? prompt : value.toString());
                return this;
            }
        });
        return combo;
    }

    private static void addRow(JPanel panel, int row, String text, Component field,
            JComponent labelTarget) {
        JLabel label = new JLabel(text);
        label.setLabelFor(labelTarget);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = row;
        constraints.anchor = GridBagConstraints.NORTHWEST;
        constraints.insets = new Insets(8, 0, 8, 16);
        panel.add(label, constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(8, 0, 8, 0);
        panel.add(field, constraints);
    }
}
