package dormrepair;

import java.util.List;

public final class DemoData {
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
}
