package dormrepair;

public record Resident(String studentId, String name, String building, String roomNumber) {
    @Override
    public String toString() {
        return name + "（" + studentId + "，" + building + " " + roomNumber + "）";
    }
}
