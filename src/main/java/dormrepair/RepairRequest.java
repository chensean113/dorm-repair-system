package dormrepair;

import java.time.LocalDateTime;

public record RepairRequest(String requestId, Resident applicant, String building,
                            String location, String equipment, String description,
                            LocalDateTime createdAt, String status, RepairPhoto photo) {
}
