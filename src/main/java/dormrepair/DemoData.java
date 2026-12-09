package dormrepair;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import javax.imageio.ImageIO;

public final class DemoData {
    public record SeedRequest(String requestId, String residentId, String building,
                              String location, String equipment, String description,
                              LocalDateTime createdAt, RequestStatus status, String photoFileName) {
    }

    private static final List<Resident> RESIDENTS = List.of(
            new Resident("R001", "測試住宿生甲", "A 棟", "301"),
            new Resident("R002", "測試住宿生乙", "B 棟", "301"),
            new Resident("R003", "測試住宿生丙", "A 棟", "302"));
    private static final List<String> BUILDINGS = List.of("A 棟", "B 棟");
    private static final List<String> ROOMS = List.of("301 房", "302 房");
    private static final List<String> LOCATIONS = List.of(
            "301 房", "302 房", "一樓飲水機區", "三樓走廊", "三樓公共浴室");
    private static final List<String> EQUIPMENT = List.of(
            "冷氣", "照明", "桌椅", "飲水機", "衛浴設備", "其他設備");
    private static final List<SeedRequest> SAMPLE_REQUESTS = List.of(
            new SeedRequest("R20261201-0001", "R001", "A 棟", "301 房", "冷氣",
                    "室內機運轉十分鐘後仍無冷風，控制面板顯示錯誤碼 E1，已附面板照片供查修參考。",
                    LocalDateTime.of(2026, 12, 1, 9, 30, 0), RequestStatus.PENDING, "ac-panel-e1.png"),
            new SeedRequest("R20261128-0001", "R001", "A 棟", "一樓飲水機區", "飲水機",
                    "溫水出水口持續滴水且接水盤已滿，請協助檢修出水閥零件。",
                    LocalDateTime.of(2026, 11, 28, 14, 15, 0), RequestStatus.IN_PROGRESS, null),
            new SeedRequest("R20261130-0001", "R002", "B 棟", "301 房", "照明",
                    "書桌上方燈管持續閃爍並伴隨啟動器異響，影響夜間閱讀。",
                    LocalDateTime.of(2026, 11, 30, 20, 10, 0), RequestStatus.ASSIGNED, null));

    private DemoData() {
    }

    public static List<Resident> residents() {
        return RESIDENTS;
    }

    public static List<String> buildings() {
        return BUILDINGS;
    }

    public static List<String> locations(String building) {
        return BUILDINGS.contains(building) ? LOCATIONS : List.of();
    }

    public static List<String> equipment() {
        return EQUIPMENT;
    }

    public static boolean isRoom(String location) {
        return ROOMS.contains(location);
    }

    public static List<SeedRequest> sampleRequests() {
        return SAMPLE_REQUESTS;
    }

    public static byte[] sampleFaultPhotoPng() throws IOException {
        BufferedImage image = new BufferedImage(640, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(241, 244, 248));
            g.fillRect(0, 0, 640, 400);

            g.setColor(new Color(255, 255, 255));
            g.fillRoundRect(90, 55, 460, 290, 24, 24);
            g.setColor(new Color(55, 65, 81));
            g.setStroke(new BasicStroke(4f));
            g.drawRoundRect(90, 55, 460, 290, 24, 24);

            g.setColor(new Color(24, 34, 48));
            g.fillRoundRect(150, 105, 340, 130, 14, 14);
            g.setColor(new Color(239, 68, 68));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 64));
            g.drawString("E1", 280, 192);

            g.setColor(new Color(75, 85, 99));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
            g.drawString("DORM A-301 / AC FAULT PHOTO", 160, 290);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
            g.drawString("Sample attachment for standalone demo", 180, 320);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output)) {
            throw new IOException("無法產生範例故障照片 PNG。");
        }
        return output.toByteArray();
    }
}
