package dormrepair;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public record RepairRequest(String requestId, Resident applicant, String building,
                            String location, String equipment, String description,
                            LocalDateTime createdAt, RequestStatus status, RepairPhoto photo) {
    public static final RequestStatus STATUS_PENDING = RequestStatus.PENDING;

    public String requestNumber() {
        return requestId;
    }

    public String faultDescription() {
        return description;
    }

    public boolean hasPhoto() {
        return photo != null;
    }

    public boolean verifyOwnership(String studentId) {
        return applicant != null && studentId != null && studentId.equals(applicant.studentId());
    }

    public static List<String> getPredefinedLocations(String building) {
        return DemoData.locations(building);
    }

    public static PhotoFiles.Content validateSubmission(Resident applicant, RepairDraft draft)
            throws ValidationException {
        return RepairValidator.validate(applicant, draft);
    }

    public static String generateRequestNumber(LocalDate date, int dailySequence)
            throws SQLException {
        if (dailySequence < 1 || dailySequence > 9999) {
            throw new SQLException("當日四碼報修編號已用完，無法建立申請。");
        }
        return "R" + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-"
                + String.format(Locale.ROOT, "%04d", dailySequence);
    }

    public static RepairRequest createRequest(String requestId, Resident applicant, String building,
            String location, String equipment, String description, LocalDateTime createdAt,
            RepairPhoto photo) {
        return new RepairRequest(requestId, applicant, building, location, equipment,
                description, createdAt, STATUS_PENDING, photo);
    }

    public static RepairRequest saveRequest(RepairStore store, Resident applicant, RepairDraft draft)
            throws ValidationException, SQLException, IOException {
        return Objects.requireNonNull(store)
                .submit(Objects.requireNonNull(applicant).studentId(), draft);
    }

    public static List<RepairRequest> getPersonalRequests(RepairStore store, String studentId)
            throws SQLException {
        return Objects.requireNonNull(store).listOwned(studentId);
    }

    public static Optional<RepairRequest> getRequestDetails(RepairStore store, String requestId,
            String studentId) throws SQLException {
        return Objects.requireNonNull(store).findOwned(studentId, requestId);
    }
}
