package dormrepair;

import java.time.LocalDateTime;

public record RepairPhoto(String photoId, String fileName, String storageReference,
                          LocalDateTime uploadedAt) {
}
