package dormrepair;

import java.nio.file.Path;

public record RepairDraft(String building, String location, String equipment,
                          String description, Path photo) {
}
