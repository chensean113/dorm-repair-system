package dormrepair;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.sqlite.SQLiteConfig;

public final class RepairStore {
    private final Path dataDirectory;
    private final Path photoDirectory;
    private final Clock clock;
    private static final String REQUEST_QUERY = """
            SELECT q.request_id, q.building, q.location, q.equipment, q.description,
                   q.created_at, q.status, r.student_id, r.name,
                   r.building AS resident_building, r.room_number,
                   p.photo_id, p.file_name, p.storage_reference, p.uploaded_at
            FROM repair_request q JOIN resident r ON r.student_id = q.resident_id
            LEFT JOIN repair_photo p ON p.request_id = q.request_id
            """;

    public RepairStore(Path dataDirectory) throws IOException, SQLException {
        this(dataDirectory, Clock.system(ZoneId.of("Asia/Taipei")));
    }

    public RepairStore(Path dataDirectory, Clock clock) throws IOException, SQLException {
        this.dataDirectory = dataDirectory.toAbsolutePath().normalize();
        this.photoDirectory = this.dataDirectory.resolve("photos");
        this.clock = clock;
        Files.createDirectories(this.photoDirectory);
        checkPhotoDirectory();
        initialize();
    }

    private Connection connect() throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        return DriverManager.getConnection("jdbc:sqlite:" + dataDirectory.resolve("dorm-repair.db"),
                config.toProperties());
    }

    private void initialize() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS resident (
                            student_id TEXT PRIMARY KEY,
                            name TEXT NOT NULL,
                            building TEXT NOT NULL,
                            room_number TEXT NOT NULL)
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS repair_request (
                            request_id TEXT PRIMARY KEY,
                            resident_id TEXT NOT NULL REFERENCES resident(student_id),
                            building TEXT NOT NULL,
                            location TEXT NOT NULL,
                            equipment TEXT NOT NULL,
                            description TEXT NOT NULL,
                            created_at TEXT NOT NULL,
                            status TEXT NOT NULL DEFAULT 'Pending')
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS repair_photo (
                            photo_id TEXT PRIMARY KEY,
                            request_id TEXT NOT NULL UNIQUE REFERENCES repair_request(request_id),
                            file_name TEXT NOT NULL,
                            storage_reference TEXT NOT NULL UNIQUE,
                            uploaded_at TEXT NOT NULL)
                        """);
                statement.executeUpdate("""
                        CREATE INDEX IF NOT EXISTS idx_request_resident
                        ON repair_request(resident_id, created_at)
                        """);
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT OR IGNORE INTO resident VALUES (?, ?, ?, ?)")) {
                    for (Resident resident : DemoData.residents()) {
                        insert.setString(1, resident.studentId());
                        insert.setString(2, resident.name());
                        insert.setString(3, resident.building());
                        insert.setString(4, resident.roomNumber());
                        insert.executeUpdate();
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    public List<Resident> residents() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT * FROM resident ORDER BY student_id")) {
            List<Resident> residents = new ArrayList<>();
            while (rows.next()) {
                residents.add(new Resident(rows.getString("student_id"), rows.getString("name"),
                        rows.getString("building"), rows.getString("room_number")));
            }
            return List.copyOf(residents);
        }
    }

    public boolean seedDemoRequestsIfEmpty() throws SQLException, IOException {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            List<Path> createdPhotos = new ArrayList<>();
            try {
                try (Statement query = connection.createStatement();
                     ResultSet rows = query.executeQuery("SELECT COUNT(*) FROM repair_request")) {
                    rows.next();
                    if (rows.getInt(1) > 0) {
                        connection.commit();
                        return false;
                    }
                }
                for (DemoData.SeedRequest seed : DemoData.sampleRequests()) {
                    try (PreparedStatement insert = connection.prepareStatement("""
                            INSERT INTO repair_request
                            (request_id, resident_id, building, location, equipment, description, created_at, status)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            """)) {
                        insert.setString(1, seed.requestId());
                        insert.setString(2, seed.residentId());
                        insert.setString(3, seed.building());
                        insert.setString(4, seed.location());
                        insert.setString(5, seed.equipment());
                        insert.setString(6, seed.description());
                        insert.setString(7, seed.createdAt().toString());
                        insert.setString(8, seed.status());
                        insert.executeUpdate();
                    }
                    if (seed.photoFileName() != null) {
                        checkPhotoDirectory();
                        String photoId = "demo-" + seed.requestId().toLowerCase(Locale.ROOT);
                        String relativePath = "photos/" + photoId + ".png";
                        RepairPhoto photo = new RepairPhoto(photoId, seed.photoFileName(),
                                relativePath, seed.createdAt());
                        createdPhotos.add(photo.copyToStorage(dataDirectory,
                                DemoData.sampleFaultPhotoPng()));
                        try (PreparedStatement insert = connection.prepareStatement(
                                "INSERT INTO repair_photo VALUES (?, ?, ?, ?, ?)")) {
                            insert.setString(1, photo.photoId());
                            insert.setString(2, seed.requestId());
                            insert.setString(3, photo.fileName());
                            insert.setString(4, photo.getStorageReference());
                            insert.setString(5, photo.uploadedAt().toString());
                            insert.executeUpdate();
                        }
                    }
                }
                connection.commit();
                return true;
            } catch (SQLException | IOException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                for (Path createdPhoto : createdPhotos) {
                    try {
                        Files.deleteIfExists(createdPhoto);
                    } catch (IOException cleanupFailure) {
                        failure.addSuppressed(cleanupFailure);
                    }
                }
                throw failure;
            }
        }
    }

    public RepairRequest submit(String residentId, RepairDraft draft)
            throws ValidationException, SQLException, IOException {
        try (Connection connection = connect()) {
            Resident applicant = resident(connection, residentId);
            PhotoFiles.Content photo = RepairRequest.validateSubmission(applicant, draft);
            String building = draft.building().strip();
            String location = draft.location().strip();
            String equipment = draft.equipment().strip();
            String description = draft.description().strip();
            Path createdPhoto = null;
            connection.setAutoCommit(false);
            try {
                LocalDateTime createdAt = LocalDateTime.now(clock);
                String requestId = nextRequestId(connection, createdAt);
                try (PreparedStatement insert = connection.prepareStatement("""
                        INSERT INTO repair_request
                        (request_id, resident_id, building, location, equipment, description, created_at, status)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
                    insert.setString(1, requestId);
                    insert.setString(2, applicant.studentId());
                    insert.setString(3, building);
                    insert.setString(4, location);
                    insert.setString(5, equipment);
                    insert.setString(6, description);
                    insert.setString(7, createdAt.toString());
                    insert.setString(8, RepairRequest.STATUS_PENDING);
                    insert.executeUpdate();
                }
                RepairPhoto savedPhoto = null;
                if (photo != null) {
                    checkPhotoDirectory();
                    String photoId = UUID.randomUUID().toString();
                    savedPhoto = RepairPhoto.attachPhoto(photoId, photo, createdAt);
                    createdPhoto = savedPhoto.copyToStorage(dataDirectory, photo.bytes());
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO repair_photo VALUES (?, ?, ?, ?, ?)")) {
                        insert.setString(1, savedPhoto.photoId());
                        insert.setString(2, requestId);
                        insert.setString(3, savedPhoto.fileName());
                        insert.setString(4, savedPhoto.getStorageReference());
                        insert.setString(5, savedPhoto.uploadedAt().toString());
                        insert.executeUpdate();
                    }
                }
                connection.commit();
                return RepairRequest.createRequest(requestId, applicant, building,
                        location, equipment, description, createdAt, savedPhoto);
            } catch (SQLException | IOException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                if (createdPhoto != null) {
                    try {
                        Files.deleteIfExists(createdPhoto);
                    } catch (IOException cleanupFailure) {
                        failure.addSuppressed(cleanupFailure);
                    }
                }
                throw failure;
            }
        }
    }

    private Resident resident(Connection connection, String residentId)
            throws SQLException, ValidationException {
        try (PreparedStatement query = connection.prepareStatement("SELECT * FROM resident WHERE student_id = ?")) {
            query.setString(1, residentId);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new ValidationException(List.of("找不到目前的測試住宿生，請重新啟動程式。"));
                }
                return new Resident(rows.getString("student_id"), rows.getString("name"),
                        rows.getString("building"), rows.getString("room_number"));
            }
        }
    }

    private String nextRequestId(Connection connection, LocalDateTime createdAt) throws SQLException {
        String prefix = "R" + createdAt.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT COALESCE(MAX(CAST(substr(request_id, 11, 4) AS INTEGER)), 0) + 1 "
                        + "FROM repair_request WHERE request_id LIKE ?")) {
            query.setString(1, prefix + "%");
            try (ResultSet rows = query.executeQuery()) {
                rows.next();
                int number = rows.getInt(1);
                return RepairRequest.generateRequestNumber(createdAt.toLocalDate(), number);
            }
        }
    }

    public List<RepairRequest> listOwned(String residentId) throws SQLException {
        try (Connection connection = connect(); PreparedStatement query = connection.prepareStatement(
                REQUEST_QUERY + " WHERE q.resident_id = ? ORDER BY q.created_at DESC, q.request_id DESC")) {
            query.setString(1, residentId);
            try (ResultSet rows = query.executeQuery()) {
                List<RepairRequest> requests = new ArrayList<>();
                while (rows.next()) {
                    requests.add(readRequest(rows));
                }
                return List.copyOf(requests);
            }
        }
    }

    public Optional<RepairRequest> findOwned(String residentId, String requestId) throws SQLException {
        try (Connection connection = connect(); PreparedStatement query = connection.prepareStatement(
                REQUEST_QUERY + " WHERE q.resident_id = ? AND q.request_id = ?")) {
            query.setString(1, residentId);
            query.setString(2, requestId);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? Optional.of(readRequest(rows)) : Optional.empty();
            }
        }
    }

    private RepairRequest readRequest(ResultSet row) throws SQLException {
        Resident resident = new Resident(row.getString("student_id"), row.getString("name"),
                row.getString("resident_building"), row.getString("room_number"));
        RepairPhoto photo = row.getString("photo_id") == null ? null
                : new RepairPhoto(row.getString("photo_id"), row.getString("file_name"),
                        row.getString("storage_reference"), LocalDateTime.parse(row.getString("uploaded_at")));
        return new RepairRequest(row.getString("request_id"), resident, row.getString("building"),
                row.getString("location"), row.getString("equipment"), row.getString("description"),
                LocalDateTime.parse(row.getString("created_at")), row.getString("status"), photo);
    }

    public Path photoPath(String residentId, String requestId) throws SQLException, IOException {
        RepairRequest request = findOwned(residentId, requestId)
                .orElseThrow(() -> new IOException("找不到這筆報修紀錄，或不屬於目前住宿生。"));
        if (!request.verifyOwnership(residentId)) {
            throw new IOException("找不到這筆報修紀錄，或不屬於目前住宿生。");
        }
        if (!request.hasPhoto()) {
            throw new IOException("這筆申請沒有附照片。");
        }
        checkPhotoDirectory();
        return request.photo().resolveStoragePath(dataDirectory, photoDirectory);
    }

    private void checkPhotoDirectory() throws IOException {
        if (!Files.isDirectory(photoDirectory)
                || !photoDirectory.toRealPath().startsWith(dataDirectory.toRealPath())) {
            throw new IOException("照片資料夾必須位於程式資料目錄內。");
        }
    }
}
