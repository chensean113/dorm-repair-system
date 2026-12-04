package dormrepair;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.filechooser.FileNameExtensionFilter;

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
    private Path selectedPhoto;
    private BiConsumer<Resident, RepairDraft> submitAction;
    private boolean busy;

    public RepairFrame() {
        super("宿舍設備報修系統");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(760, 580));
        setSize(950, 700);
        setLocationRelativeTo(null);

        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JLabel title = new JLabel("提交報修申請");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        content.add(title, BorderLayout.NORTH);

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
        resident.addActionListener(event -> resetForm());
        building.addActionListener(event -> updateLocations());
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.getAccessibleContext().setAccessibleName("故障說明，必填");

        JPanel form = new JPanel(new GridBagLayout());
        addRow(form, 0, "預設測試住宿生", resident, resident);
        addRow(form, 1, "居住資料", residence, residence);
        addRow(form, 2, "宿舍棟別＊", building, building);
        addRow(form, 3, "房間／公共區域＊", location, location);
        addRow(form, 4, "故障設備＊", equipment, equipment);
        addRow(form, 5, "故障說明＊", new JScrollPane(description), description);

        JPanel photoButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        photoButtons.add(choosePhoto);
        photoButtons.add(javax.swing.Box.createHorizontalStrut(8));
        photoButtons.add(removePhoto);
        JPanel photoControls = new JPanel(new BorderLayout(0, 8));
        photoControls.add(photoButtons, BorderLayout.NORTH);
        photoControls.add(photoName, BorderLayout.CENTER);
        photoControls.add(new JLabel("選填：JPG／PNG，最多 1 張，檔案大小不超過 5 MB。"),
                BorderLayout.SOUTH);
        addRow(form, 6, "故障照片", photoControls, choosePhoto);

        GridBagConstraints filler = new GridBagConstraints();
        filler.gridx = 0;
        filler.gridy = 7;
        filler.gridwidth = 2;
        filler.weighty = 1;
        form.add(new JPanel(), filler);
        JScrollPane formScroll = new JScrollPane(form);
        formScroll.setBorder(BorderFactory.createEmptyBorder());
        formScroll.getVerticalScrollBar().setUnitIncrement(18);
        content.add(formScroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.add(status, BorderLayout.CENTER);
        footer.add(submit, BorderLayout.EAST);
        content.add(footer, BorderLayout.SOUTH);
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
                description, choosePhoto)) {
            control.setEnabled(!busy);
        }
        removePhoto.setEnabled(!busy && selectedPhoto != null);
        submit.setEnabled(!busy && submitAction != null && currentResident() != null);
        status.setText(busy ? "正在處理，請稍候……" : "請填寫報修資料，＊為必填欄位。");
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
