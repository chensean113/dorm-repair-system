package dormrepair;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RepairStoreTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-04T03:04:05Z"), ZoneId.of("Asia/Taipei"));
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 4, 11, 4, 5);

    @TempDir
    Path temporaryDirectory;

    private Path dataDirectory;
    private RepairStore store;

    @BeforeEach
    void createStore() throws Exception {
        dataDirectory = temporaryDirectory.resolve("data");
        store = new RepairStore(dataDirectory, CLOCK);
    }

    @Test
    void savesAnUnattachedRequestWithFixedTimeAndOriginalQuotedText() throws Exception {
        String equipment = "冷氣「3 號」與 O'Reilly 的設備";
        String description = "住戶說：\"運轉 10 分鐘仍不冷\"；顯示『E1』，請保留 '原文'。";
        RepairDraft draft = new RepairDraft("  A 棟 \n", "\t301 房  ",
                "  " + equipment + "  ", "\n  " + description + " \t", null);

        RepairRequest saved = store.submit("R001", draft);

        assertEquals("R20261204-0001", saved.requestId());
        assertEquals("R001", saved.applicant().studentId());
        assertEquals("A 棟", saved.building());
        assertEquals("301 房", saved.location());
        assertEquals(equipment, saved.equipment());
        assertEquals(description, saved.description());
        assertEquals(CREATED_AT, saved.createdAt());
        assertEquals(RequestStatus.PENDING, saved.status());
        assertNull(saved.photo());
        assertEquals(saved, store.findOwned("R001", saved.requestId()).orElseThrow());
        assertEquals(1, countRows("repair_request"));
        assertEquals(0, countRows("repair_photo"));
        assertTrue(photoFileNames().isEmpty());
    }

    @Test
    void listsSeededPresetResidentsInOrder() throws Exception {
        assertEquals(List.of("R001", "R002", "R003"),
                store.residents().stream().map(Resident::studentId).toList());
        assertEquals(DemoData.residents(), store.residents());
    }

    @Test
    void seedsPresetDemoRequestsOnlyWhenDatabaseIsEmpty() throws Exception {
        assertTrue(store.seedDemoRequestsIfEmpty());
        assertEquals(3, countRows("repair_request"));
        assertEquals(1, countRows("repair_photo"));

        List<RepairRequest> r001Requests = store.listOwned("R001");
        assertEquals(2, r001Requests.size());
        assertEquals("R20261201-0001", r001Requests.get(0).requestId());
        assertEquals(RequestStatus.PENDING, r001Requests.get(0).status());
        assertTrue(r001Requests.get(0).hasPhoto());
        Path seededPhoto = store.photoPath("R001", "R20261201-0001");
        assertTrue(Files.isRegularFile(seededPhoto));
        assertNotNull(PhotoFiles.load(seededPhoto).preview());
        assertEquals("R20261128-0001", r001Requests.get(1).requestId());
        assertEquals(RequestStatus.IN_PROGRESS, r001Requests.get(1).status());
        assertFalse(r001Requests.get(1).hasPhoto());

        List<RepairRequest> r002Requests = store.listOwned("R002");
        assertEquals(1, r002Requests.size());
        assertEquals(RequestStatus.ASSIGNED, r002Requests.get(0).status());
        assertTrue(store.listOwned("R003").isEmpty());

        assertFalse(store.seedDemoRequestsIfEmpty());
        assertEquals(3, countRows("repair_request"));
        assertEquals(1, countRows("repair_photo"));

        RepairStore nonEmptyStore = new RepairStore(temporaryDirectory.resolve("non-empty-data"), CLOCK);
        nonEmptyStore.submit("R001", draftFor("R001", null));
        assertFalse(nonEmptyStore.seedDemoRequestsIfEmpty());
        assertEquals(1, nonEmptyStore.listOwned("R001").size());
        assertTrue(nonEmptyStore.listOwned("R002").isEmpty());
    }

    @Test
    void acceptsACommonAreaInTheResidentsOwnBuilding() throws Exception {
        RepairDraft draft = new RepairDraft("A 棟", "一樓飲水機區", "飲水機", "持續漏水", null);

        RepairRequest saved = store.submit("R001", draft);

        assertEquals("一樓飲水機區", saved.location());
        assertEquals(RequestStatus.PENDING, saved.status());
        assertEquals(saved, store.findOwned("R001", saved.requestId()).orElseThrow());
    }

    @Test
    void copiesPhotoAndCanReadTheCopyAfterSourceDeletionAndRestart() throws Exception {
        Path source = photo("incoming/故障照片.png", 0x2288AA);
        byte[] original = Files.readAllBytes(source);

        RepairRequest saved = store.submit("R001", draftFor("R001", source));
        RepairPhoto photo = saved.photo();
        assertNotNull(photo);
        assertEquals("故障照片.png", photo.fileName());
        assertEquals(CREATED_AT, photo.uploadedAt());
        assertFalse(Path.of(photo.storageReference()).isAbsolute());
        assertTrue(photo.storageReference().startsWith("photos/"));
        Path managed = store.photoPath("R001", saved.requestId());
        assertTrue(managed.startsWith(dataDirectory.resolve("photos").toAbsolutePath()));
        assertNotEquals(source.toRealPath(), managed.toRealPath());
        assertArrayEquals(original, Files.readAllBytes(managed));

        Files.delete(source);
        RepairStore restarted = new RepairStore(dataDirectory, CLOCK);

        assertEquals(saved, restarted.findOwned("R001", saved.requestId()).orElseThrow());
        assertArrayEquals(original, Files.readAllBytes(restarted.photoPath("R001", saved.requestId())));
        assertEquals(1, countRows("repair_request"));
        assertEquals(1, countRows("repair_photo"));
    }

    @Test
    void copiedDataDirectoryResolvesPhotosFromItsNewLocation() throws Exception {
        Path source = photo("incoming/move.png", 0xBB3366);
        RepairRequest saved = store.submit("R001", draftFor("R001", source));
        byte[] expected = Files.readAllBytes(source);
        Path originalManaged = store.photoPath("R001", saved.requestId());
        Path movedData = temporaryDirectory.resolve("relocated/data");
        copyDirectory(dataDirectory, movedData);
        Files.delete(source);
        Files.delete(originalManaged);

        RepairStore moved = new RepairStore(movedData, CLOCK);
        RepairRequest loaded = moved.findOwned("R001", saved.requestId()).orElseThrow();
        Path movedPhoto = moved.photoPath("R001", saved.requestId());

        assertEquals(saved, loaded);
        assertTrue(movedPhoto.startsWith(movedData.toAbsolutePath()));
        assertNotEquals(originalManaged, movedPhoto);
        assertArrayEquals(expected, Files.readAllBytes(movedPhoto));
    }

    @Test
    void listsDetailsAndPhotosAreOwnedAndQueriesPreserveStoredStatuses() throws Exception {
        RepairRequest first = store.submit("R001", draftFor("R001", photo("a.png", 0xCC0000)));
        RepairRequest second = store.submit("R002", draftFor("R002", photo("b.png", 0x0000CC)));
        RepairRequest third = store.submit("R001", draftFor("R001", null));
        updateStatus(first.requestId(), "In Progress");
        updateStatus(second.requestId(), "Assigned");
        Map<String, String> before = storedStatuses();

        List<RepairRequest> firstResident = store.listOwned("R001");
        List<RepairRequest> secondResident = store.listOwned("R002");
        assertEquals(List.of(third.requestId(), first.requestId()),
                firstResident.stream().map(RepairRequest::requestId).toList());
        assertEquals(List.of(second.requestId()),
                secondResident.stream().map(RepairRequest::requestId).toList());
        assertTrue(store.listOwned("R003").isEmpty());
        assertEquals(RequestStatus.IN_PROGRESS, store.findOwned("R001", first.requestId()).orElseThrow().status());
        assertEquals(RequestStatus.ASSIGNED, store.findOwned("R002", second.requestId()).orElseThrow().status());
        assertTrue(store.findOwned("R002", first.requestId()).isEmpty());
        assertTrue(store.findOwned("R001", second.requestId()).isEmpty());
        assertTrue(store.findOwned("R001", "missing-request").isEmpty());
        assertArrayEquals(Files.readAllBytes(temporaryDirectory.resolve("a.png")),
                Files.readAllBytes(store.photoPath("R001", first.requestId())));
        assertArrayEquals(Files.readAllBytes(temporaryDirectory.resolve("b.png")),
                Files.readAllBytes(store.photoPath("R002", second.requestId())));
        assertThrows(IOException.class, () -> store.photoPath("R002", first.requestId()));
        assertThrows(IOException.class, () -> store.photoPath("R001", second.requestId()));
        assertThrows(IOException.class, () -> store.photoPath("R001", third.requestId()));

        assertEquals(before, storedStatuses());
    }

    @Test
    void sameDayNumberingContinuesAcrossReopenedStores() throws Exception {
        RepairRequest first = store.submit("R001", draftFor("R001", null));
        RepairStore reopened = new RepairStore(dataDirectory, CLOCK);
        RepairRequest second = reopened.submit("R002", draftFor("R002", null));
        RepairRequest third = store.submit("R001", draftFor("R001", null));

        assertEquals("R20261204-0001", first.requestId());
        assertEquals("R20261204-0002", second.requestId());
        assertEquals("R20261204-0003", third.requestId());
        assertEquals(3, countRows("repair_request"));
    }

    @Test
    void concurrentSubmissionsAcrossStoreInstancesHaveUniqueNumbers() throws Exception {
        List<RepairStore> stores = List.of(store, new RepairStore(dataDirectory, CLOCK),
                new RepairStore(dataDirectory, CLOCK));
        int count = 8;
        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<RepairRequest>> submitted = new ArrayList<>();
        try {
            for (int index = 0; index < count; index++) {
                RepairStore selectedStore = stores.get(index % stores.size());
                submitted.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return selectedStore.submit("R001", draftFor("R001", null));
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Workers did not reach the start gate.");
            start.countDown();
            Set<String> numbers = new TreeSet<>();
            for (Future<RepairRequest> result : submitted) {
                numbers.add(result.get(15, TimeUnit.SECONDS).requestId());
            }
            Set<String> expected = IntStream.rangeClosed(1, count)
                    .mapToObj(number -> String.format(Locale.ROOT, "R20261204-%04d", number))
                    .collect(Collectors.toSet());

            assertEquals(expected, numbers);
            assertEquals(count, countRows("repair_request"));
            assertEquals(count, store.listOwned("R001").size());
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void accepts9999AndRejectsTheNextRequestWithoutWritingAnything() throws Exception {
        RepairRequest first = store.submit("R001", draftFor("R001", null));
        try (Connection connection = connection(); PreparedStatement update = connection.prepareStatement(
                "UPDATE repair_request SET request_id = ? WHERE request_id = ?")) {
            update.setString(1, "R20261204-9998");
            update.setString(2, first.requestId());
            assertEquals(1, update.executeUpdate());
        }
        RepairRequest last = store.submit("R001", draftFor("R001", null));

        SQLException failure = assertThrows(SQLException.class,
                () -> store.submit("R001", draftFor("R001", null)));

        assertEquals("R20261204-9999", last.requestId());
        assertTrue(failure.getMessage().contains("編號"));
        assertTrue(failure.getMessage().contains("用完"));
        assertEquals(2, countRows("repair_request"));
        assertEquals(0, countRows("repair_photo"));
        assertTrue(photoFileNames().isEmpty());
    }

    @Test
    void photoWriteFailureRollsBackRequestAndPreservesExistingFiles() throws Exception {
        RepairRequest existing = store.submit("R001", draftFor("R001", null));
        Path source = photo("incoming/write-failure.png", 0x114477);
        byte[] sourceBytes = Files.readAllBytes(source);
        Path blockedDirectory = dataDirectory.resolve("photos");
        Files.delete(blockedDirectory);
        byte[] sentinel = "既有檔案不可被刪除".getBytes(StandardCharsets.UTF_8);
        Files.write(blockedDirectory, sentinel);

        assertThrows(IOException.class, () -> store.submit("R001", draftFor("R001", source)));

        assertEquals(1, countRows("repair_request"));
        assertEquals(0, countRows("repair_photo"));
        assertEquals(List.of(existing), store.listOwned("R001"));
        assertTrue(store.findOwned("R001", "R20261204-0002").isEmpty());
        assertArrayEquals(sentinel, Files.readAllBytes(blockedDirectory));
        assertArrayEquals(sourceBytes, Files.readAllBytes(source));
    }

    @Test
    void databaseFailureAfterPhotoCopyRollsBackAndOnlyRemovesTheNewCopy() throws Exception {
        Path oldSource = photo("incoming/existing.png", 0x228833);
        RepairRequest existing = store.submit("R001", draftFor("R001", oldSource));
        Path oldCopy = store.photoPath("R001", existing.requestId());
        byte[] oldSourceBytes = Files.readAllBytes(oldSource);
        byte[] oldCopyBytes = Files.readAllBytes(oldCopy);
        Path newSource = photo("incoming/new.png", 0x882233);
        byte[] newSourceBytes = Files.readAllBytes(newSource);
        Set<String> filesBefore = photoFileNames();
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TRIGGER reject_photo_insert BEFORE INSERT ON repair_photo
                    BEGIN SELECT RAISE(ABORT, 'forced photo insert failure'); END
                    """);
        }

        SQLException failure = assertThrows(SQLException.class,
                () -> store.submit("R001", draftFor("R001", newSource)));

        assertTrue(failure.getMessage().contains("forced photo insert failure"));
        assertEquals(1, countRows("repair_request"));
        assertEquals(1, countRows("repair_photo"));
        assertEquals(List.of(existing), store.listOwned("R001"));
        assertTrue(store.findOwned("R001", "R20261204-0002").isEmpty());
        assertEquals(filesBefore, photoFileNames());
        assertArrayEquals(oldCopyBytes, Files.readAllBytes(oldCopy));
        assertArrayEquals(oldSourceBytes, Files.readAllBytes(oldSource));
        assertArrayEquals(newSourceBytes, Files.readAllBytes(newSource));
    }

    @Test
    void unknownResidentIsRejectedWithoutSavingARequest() throws Exception {
        assertThrows(ValidationException.class,
                () -> store.submit("unknown-resident", draftFor("R001", null)));

        assertEquals(0, countRows("repair_request"));
        assertEquals(0, countRows("repair_photo"));
        assertTrue(photoFileNames().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "A 棟,999 房",
            "A 棟,302 房",
            "B 棟,301 房",
            "B 棟,一樓飲水機區",
            "不存在棟別,301 房"
    })
    void fabricatedOrIneligibleLocationsAreRejectedWithoutSaving(String building, String location)
            throws Exception {
        RepairDraft draft = new RepairDraft(building, location, "冷氣", "無法運轉", null);

        assertThrows(ValidationException.class, () -> store.submit("R001", draft));

        assertEquals(0, countRows("repair_request"));
        assertEquals(0, countRows("repair_photo"));
        assertTrue(photoFileNames().isEmpty());
    }

    private RepairDraft draftFor(String residentId, Path photo) {
        Resident resident = DemoData.residents().stream()
                .filter(item -> item.studentId().equals(residentId)).findFirst().orElseThrow();
        return new RepairDraft(resident.building(), resident.roomNumber() + " 房", "冷氣", "冷氣不冷", photo);
    }

    private Path photo(String relativePath, int rgb) throws IOException {
        Path path = temporaryDirectory.resolve(relativePath);
        Files.createDirectories(path.getParent());
        BufferedImage image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, rgb);
        assertTrue(ImageIO.write(image, "png", path.toFile()));
        return path;
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + dataDirectory.resolve("dorm-repair.db"));
    }

    private int countRows(String table) throws SQLException {
        try (Connection connection = connection(); Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private void updateStatus(String requestId, String status) throws SQLException {
        try (Connection connection = connection(); PreparedStatement update = connection.prepareStatement(
                "UPDATE repair_request SET status = ? WHERE request_id = ?")) {
            update.setString(1, status);
            update.setString(2, requestId);
            assertEquals(1, update.executeUpdate());
        }
    }

    private Map<String, String> storedStatuses() throws SQLException {
        try (Connection connection = connection(); Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery("SELECT request_id, status FROM repair_request ORDER BY request_id")) {
            Map<String, String> statuses = new LinkedHashMap<>();
            while (rows.next()) {
                statuses.put(rows.getString(1), rows.getString(2));
            }
            return statuses;
        }
    }

    private Set<String> photoFileNames() throws IOException {
        try (Stream<Path> files = Files.list(dataDirectory.resolve("photos"))) {
            return files.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                    .collect(Collectors.toSet());
        }
    }

    private static void copyDirectory(Path source, Path destination) throws IOException {
        try (Stream<Path> paths = Files.walk(source)) {
            for (Path path : paths.toList()) {
                Path copy = destination.resolve(source.relativize(path));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(copy);
                } else {
                    Files.copy(path, copy);
                }
            }
        }
    }
}
