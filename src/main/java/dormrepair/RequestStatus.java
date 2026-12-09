package dormrepair;

import java.util.Objects;

public enum RequestStatus {
    PENDING("Pending"),
    ASSIGNED("Assigned"),
    IN_PROGRESS("In Progress"),
    PENDING_CONFIRMATION("Pending Confirmation"),
    COMPLETED("Completed");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static RequestStatus fromLabel(String value) {
        Objects.requireNonNull(value, "報修狀態不可為 null。");
        String cleaned = value.strip();
        for (RequestStatus status : values()) {
            if (status.label.equalsIgnoreCase(cleaned) || status.name().equalsIgnoreCase(cleaned)) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的報修狀態：" + value);
    }

    @Override
    public String toString() {
        return label;
    }
}
