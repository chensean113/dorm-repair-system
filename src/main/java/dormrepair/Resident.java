package dormrepair;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record Resident(String studentId, String name, String building, String roomNumber) {
    public String studentNumber() {
        return studentId;
    }

    public String getResidenceInfo() {
        return building + "／" + normalizeRoomLabel(roomNumber);
    }

    public static String normalizeRoomLabel(String roomNumber) {
        String room = clean(roomNumber);
        if (room.isEmpty()) {
            return "";
        }
        if (room.endsWith(" 房")) {
            return room;
        }
        if (room.endsWith("房")) {
            return room.substring(0, room.length() - 1).strip() + " 房";
        }
        return room + " 房";
    }

    public boolean isRoomLocationEligible(String targetBuilding, String targetLocation) {
        String ownBuilding = clean(building);
        String ownRoom = normalizeRoomLabel(roomNumber);
        return !ownBuilding.isEmpty() && !ownRoom.isEmpty()
                && clean(targetBuilding).equals(ownBuilding)
                && clean(targetLocation).equals(ownRoom);
    }

    public boolean isCommonAreaEligible(String targetBuilding) {
        String ownBuilding = clean(building);
        return !ownBuilding.isEmpty() && clean(targetBuilding).equals(ownBuilding);
    }

    public boolean isEligibleLocation(String targetBuilding, String targetLocation) {
        String reqBuilding = clean(targetBuilding);
        String reqLocation = clean(targetLocation);
        if (clean(building).isEmpty() || clean(roomNumber).isEmpty()
                || !DemoData.locations(reqBuilding).contains(reqLocation)) {
            return false;
        }
        return DemoData.isRoom(reqLocation)
                ? isRoomLocationEligible(reqBuilding, reqLocation)
                : isCommonAreaEligible(reqBuilding);
    }

    public RepairRequest submitRepairRequest(RepairStore store, RepairDraft draft)
            throws ValidationException, SQLException, IOException {
        return Objects.requireNonNull(store).submit(studentId, draft);
    }

    public List<RepairRequest> queryPersonalRecords(RepairStore store) throws SQLException {
        return Objects.requireNonNull(store).listOwned(studentId);
    }

    public Optional<RepairRequest> viewRequestDetails(RepairStore store, String requestId)
            throws SQLException {
        return Objects.requireNonNull(store).findOwned(studentId, requestId);
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }

    @Override
    public String toString() {
        return name + "（" + studentId + "，" + building + " " + roomNumber + "）";
    }
}
