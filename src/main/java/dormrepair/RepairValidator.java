package dormrepair;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class RepairValidator {
    private RepairValidator() {
    }

    public static PhotoFiles.Content validate(Resident resident, RepairDraft draft)
            throws ValidationException {
        List<String> errors = new ArrayList<>();
        if (draft == null) {
            throw new ValidationException(List.of("請填寫報修資料。"));
        }
        boolean identified = resident != null && !clean(resident.studentId()).isEmpty()
                && !clean(resident.building()).isEmpty() && !clean(resident.roomNumber()).isEmpty();
        if (!identified) {
            errors.add("無法識別住宿生或居住資料不完整。");
        }

        String building = clean(draft.building());
        String location = clean(draft.location());
        if (building.isEmpty()) {
            errors.add("請選擇宿舍棟別。");
        } else if (!DemoData.buildings().contains(building)) {
            errors.add("請選擇有效的宿舍棟別。");
        }
        if (location.isEmpty()) {
            errors.add("請選擇房號或公共區域。");
        } else if (!DemoData.locations(building).contains(location)) {
            errors.add("請選擇有效的報修位置。");
        }
        if (clean(draft.equipment()).isEmpty()) {
            errors.add("請填寫或選擇設備。");
        }
        if (clean(draft.description()).isEmpty()) {
            errors.add("請填寫故障說明。");
        }

        if (identified && DemoData.locations(building).contains(location)) {
            boolean sameBuilding = building.equals(clean(resident.building()));
            if (DemoData.isRoom(location)) {
                if (!sameBuilding || !location.equals(normalizeRoomLabel(resident.roomNumber()))) {
                    errors.add("房間設備限本人居住房間報修。");
                }
            } else if (!sameBuilding) {
                errors.add("公共區域設備限本人居住棟別報修。");
            }
        }

        PhotoFiles.Content photo = null;
        if (draft.photo() != null) {
            try {
                photo = PhotoFiles.load(draft.photo());
            } catch (IOException exception) {
                errors.add("照片無法使用：" + exception.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return photo;
    }

    private static String normalizeRoomLabel(String roomNumber) {
        String room = clean(roomNumber);
        if (room.endsWith(" 房")) {
            return room;
        }
        if (room.endsWith("房")) {
            return room.substring(0, room.length() - 1).strip() + " 房";
        }
        return room + " 房";
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }
}
