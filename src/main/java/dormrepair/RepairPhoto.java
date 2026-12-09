package dormrepair;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Objects;

public record RepairPhoto(String photoId, String fileName, String storageReference,
                          LocalDateTime uploadedAt) {
    public static RepairPhoto attachPhoto(String photoId, PhotoFiles.Content content,
            LocalDateTime uploadedAt) {
        Objects.requireNonNull(photoId);
        Objects.requireNonNull(content);
        Objects.requireNonNull(uploadedAt);
        String relativePath = "photos/" + photoId + "." + content.extension();
        return new RepairPhoto(photoId, content.fileName(), relativePath, uploadedAt);
    }

    public String getStorageReference() {
        return storageReference;
    }

    public Path copyToStorage(Path dataDirectory, byte[] bytes) throws IOException {
        Path destination = dataDirectory.resolve(storageReference);
        boolean created = false;
        try (OutputStream output = Files.newOutputStream(destination,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            created = true;
            output.write(bytes);
            return destination;
        } catch (IOException | RuntimeException failure) {
            if (created) {
                try {
                    Files.deleteIfExists(destination);
                } catch (IOException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
    }

    public boolean savePhotoRecord(Connection connection, String requestId) throws SQLException {
        Objects.requireNonNull(connection);
        Objects.requireNonNull(requestId);
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO repair_photo VALUES (?, ?, ?, ?, ?)")) {
            insert.setString(1, photoId);
            insert.setString(2, requestId);
            insert.setString(3, fileName);
            insert.setString(4, storageReference);
            insert.setString(5, uploadedAt.toString());
            return insert.executeUpdate() == 1;
        }
    }

    public Path resolveStoragePath(Path dataDirectory, Path photoDirectory) throws IOException {
        Path relative = Path.of(storageReference);
        Path path = dataDirectory.resolve(relative).normalize();
        if (relative.isAbsolute() || !path.startsWith(photoDirectory)
                || !Files.isRegularFile(path)
                || !path.toRealPath().startsWith(photoDirectory.toRealPath())) {
            throw new IOException("照片檔案不存在，或儲存位置無效。");
        }
        return path;
    }
}
