package dormrepair;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DomainModelTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-07T04:05:06Z"), ZoneId.of("Asia/Taipei"));

    @TempDir
    Path temporaryDirectory;

    private RepairStore store;
    private Resident resident;

    @BeforeEach
    void setup() throws Exception {
        store = new RepairStore(temporaryDirectory.resolve("data"), CLOCK);
        resident = DemoData.residents().get(0);
    }

    @Test
    void residentDomainMethodsProvideProfileEligibilityAndSubmissionDelegation() throws Exception {
        assertEquals("R001", resident.studentNumber());
        assertEquals("A 棟／301 房", resident.getResidenceInfo());
        assertTrue(resident.isEligibleLocation("A 棟", "301 房"));
        assertTrue(resident.isEligibleLocation("A 棟", "一樓飲水機區"));
        assertFalse(resident.isEligibleLocation("A 棟", "302 房"));
        assertFalse(resident.isEligibleLocation("B 棟", "一樓飲水機區"));

        RepairDraft draft = new RepairDraft("A 棟", "301 房", "冷氣", "異音測試", null);
        RepairRequest submitted = resident.submitRepairRequest(store, draft);
        List<RepairRequest> records = resident.queryPersonalRecords(store);

        assertEquals(1, records.size());
        assertEquals(submitted, records.get(0));
        assertEquals(submitted,
                resident.viewRequestDetails(store, submitted.requestId()).orElseThrow());
    }

    @Test
    void repairRequestDomainMethodsValidateGenerateCreateAndVerifyOwnership() throws Exception {
        assertEquals(DemoData.locations("A 棟"), RepairRequest.getPredefinedLocations("A 棟"));
        assertEquals("R20261207-0001",
                RepairRequest.generateRequestNumber(LocalDate.of(2026, 12, 7), 1));
        assertThrows(SQLException.class,
                () -> RepairRequest.generateRequestNumber(LocalDate.of(2026, 12, 7), 10000));

        RepairDraft draft = new RepairDraft("A 棟", "301 房", "照明", "閃爍", null);
        RepairRequest.validateSubmission(resident, draft);

        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 5, 6);
        RepairRequest created = RepairRequest.createRequest("R20261207-0001", resident,
                "A 棟", "301 房", "照明", "閃爍", now, null);

        assertEquals("R20261207-0001", created.requestNumber());
        assertEquals("閃爍", created.faultDescription());
        assertEquals(RequestStatus.PENDING, created.status());
        assertEquals("Pending", created.status().label());
        assertFalse(created.hasPhoto());
        assertTrue(created.verifyOwnership("R001"));
        assertFalse(created.verifyOwnership("R002"));

        RepairRequest saved = RepairRequest.saveRequest(store, resident, draft);
        assertEquals(List.of(saved), RepairRequest.getPersonalRequests(store, "R001"));
        assertEquals(saved,
                RepairRequest.getRequestDetails(store, saved.requestId(), "R001").orElseThrow());
        assertTrue(RepairRequest.getRequestDetails(store, saved.requestId(), "R002").isEmpty());
    }

    @Test
    void repairPhotoDomainMethodsAttachCopyAndResolveRelativePath() throws Exception {
        Path source = temporaryDirectory.resolve("panel.png");
        assertTrue(ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB),
                "png", source.toFile()));
        PhotoFiles.Content content = PhotoFiles.load(source);
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 5, 6);

        RepairPhoto photo = RepairPhoto.attachPhoto("demo-photo-1", content, now);
        assertEquals("photos/demo-photo-1.png", photo.getStorageReference());

        Path dataDir = temporaryDirectory.resolve("data");
        Files.createDirectories(dataDir.resolve("photos"));
        Path copied = photo.copyToStorage(dataDir, content.bytes());
        assertTrue(Files.isRegularFile(copied));
        Path resolved = photo.resolveStoragePath(dataDir, dataDir.resolve("photos"));
        assertEquals(copied.toRealPath(), resolved.toRealPath());

        RepairRequest saved = RepairRequest.saveRequest(store, resident,
                new RepairDraft("A 棟", "301 房", "冷氣", "面板故障", source));
        assertNotNull(saved.photo());
        assertTrue(saved.hasPhoto());
        assertTrue(saved.photo().getStorageReference().startsWith("photos/"));

        RepairRequest withoutPhoto = RepairRequest.saveRequest(store, resident,
                new RepairDraft("A 棟", "301 房", "桌椅", "桌面鬆動", null));
        RepairPhoto extraPhoto = RepairPhoto.attachPhoto("demo-photo-2", content, now);
        extraPhoto.copyToStorage(temporaryDirectory.resolve("data"), content.bytes());
        try (Connection connection = DriverManager.getConnection(
                "jdbc:sqlite:" + temporaryDirectory.resolve("data").resolve("dorm-repair.db"))) {
            assertTrue(extraPhoto.savePhotoRecord(connection, withoutPhoto.requestId()));
        }
        RepairRequest reloaded = RepairRequest.getRequestDetails(store, withoutPhoto.requestId(), "R001")
                .orElseThrow();
        assertEquals(extraPhoto, reloaded.photo());
    }

    @Test
    void requestStatusEnumCoversAllUmlLifecycleStates() {
        assertEquals(List.of("Pending", "Assigned", "In Progress", "Pending Confirmation", "Completed"),
                List.of(RequestStatus.values()).stream().map(RequestStatus::label).toList());
        for (RequestStatus status : RequestStatus.values()) {
            assertEquals(status, RequestStatus.fromLabel(status.label()));
            assertEquals(status, RequestStatus.fromLabel(status.name()));
        }
        assertThrows(IllegalArgumentException.class, () -> RequestStatus.fromLabel("Unknown"));
        assertThrows(NullPointerException.class, () -> RequestStatus.fromLabel(null));
    }
}
