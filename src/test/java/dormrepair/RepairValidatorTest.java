package dormrepair;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class RepairValidatorTest {
    private final Resident resident = DemoData.residents().get(0);
    @TempDir
    Path temporary;

    @Test
    void acceptsOwnRoomWithoutPhoto() throws Exception {
        assertNull(RepairValidator.validate(resident, draft("A 棟", "301 房", null)));
    }

    @Test
    void acceptsOwnBuildingCommonArea() throws Exception {
        assertNull(RepairValidator.validate(resident, draft("A 棟", "三樓公共浴室", null)));
    }

    @Test
    void trimsFieldsBeforeCheckingThem() throws Exception {
        RepairDraft input = new RepairDraft(" A 棟 ", " 301 房 ", " 冷氣 ", " 不會冷 ", null);
        assertNull(RepairValidator.validate(resident, input));
    }

    static Stream<RepairDraft> missingFields() {
        return Stream.of(new RepairDraft(null, null, null, null, null),
                new RepairDraft(" \t", "\n ", "  ", "\r\n\t ", null));
    }

    @ParameterizedTest
    @MethodSource("missingFields")
    void reportsEveryMissingRequiredField(RepairDraft input) {
        ValidationException exception = assertThrows(ValidationException.class,
                () -> RepairValidator.validate(resident, input));
        assertEquals(4, exception.errors().size());
        assertThrows(UnsupportedOperationException.class, () -> exception.errors().add("other"));
    }

    @Test
    void allowsDescriptionToBeCorrectedAfterRejection() throws Exception {
        RepairDraft incomplete = new RepairDraft("A 棟", "301 房", "冷氣", " \t ", null);
        assertThrows(ValidationException.class, () -> RepairValidator.validate(resident, incomplete));
        assertNull(RepairValidator.validate(resident, draft("A 棟", "301 房", null)));
    }

    @Test
    void rejectsFullWidthWhitespaceDescription() {
        RepairDraft incomplete = new RepairDraft("A 棟", "301 房", "冷氣", "\u3000\u3000", null);
        assertThrows(ValidationException.class, () -> RepairValidator.validate(resident, incomplete));
    }

    @Test
    void rejectsMissingIdentityAndMissingDraftWithoutNullPointerErrors() {
        assertThrows(ValidationException.class,
                () -> RepairValidator.validate(null, draft("A 棟", "301 房", null)));
        assertThrows(ValidationException.class, () -> RepairValidator.validate(resident, null));
    }

    @ParameterizedTest
    @CsvSource({"A 棟,302 房", "B 棟,301 房", "B 棟,三樓走廊", "C 棟,301 房", "A 棟,不存在區域"})
    void rejectsIneligibleOrUnknownLocations(String building, String location) {
        assertThrows(ValidationException.class,
                () -> RepairValidator.validate(resident, draft(building, location, null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpg", "jpeg", "PNG", "JpEg"})
    void acceptsRealPngAndJpegWithCaseInsensitiveExtensions(String extension) throws Exception {
        String format = extension.equalsIgnoreCase("png") ? "png" : "jpg";
        Path path = image(format, "故障照片." + extension, 40, 30);
        PhotoFiles.Content photo = RepairValidator.validate(resident, draft("A 棟", "301 房", path));
        assertNotNull(photo);
        assertEquals(path.getFileName().toString(), photo.fileName());
        assertEquals(format, photo.extension());
        assertArrayEquals(Files.readAllBytes(path), photo.bytes());
        assertNotNull(photo.preview());
    }

    @Test
    void createsBoundedPreviewAndKeepsOriginalSnapshot() throws Exception {
        Path path = image("png", "large.png", 2400, 1800);
        PhotoFiles.Content photo = PhotoFiles.load(path);
        assertTrue(photo.preview().getWidth() <= 900);
        assertTrue(photo.preview().getHeight() <= 600);
        byte[] snapshot = Files.readAllBytes(path);
        Files.write(path, new byte[] {0});
        assertArrayEquals(snapshot, photo.bytes());
    }

    @ParameterizedTest
    @CsvSource({"png,jpg", "jpg,png"})
    void rejectsContentDisguisedWithAnotherImageExtension(String format, String extension)
            throws Exception {
        Path path = image(format, "wrong." + extension, 20, 20);
        assertThrows(ValidationException.class,
                () -> RepairValidator.validate(resident, draft("A 棟", "301 房", path)));
    }

    @Test
    void rejectsUnsupportedExtensionAndDamagedContent() throws Exception {
        Path unsupported = image("png", "fault.gif", 20, 20);
        Path damaged = Files.write(temporary.resolve("damaged.png"), new byte[] {1, 2, 3, 4});
        for (Path path : new Path[] {unsupported, damaged}) {
            assertThrows(ValidationException.class,
                    () -> RepairValidator.validate(resident, draft("A 棟", "301 房", path)));
        }
    }

    @Test
    void acceptsCapacityBoundaryAndRejectsOneByteOverIt() throws Exception {
        Path path = image("png", "boundary.png", 20, 20);
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            file.setLength(PhotoFiles.MAX_BYTES);
        }
        assertNotNull(RepairValidator.validate(resident, draft("A 棟", "301 房", path)));
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            file.setLength(PhotoFiles.MAX_BYTES + 1L);
        }
        assertThrows(ValidationException.class,
                () -> RepairValidator.validate(resident, draft("A 棟", "301 房", path)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"301 房", "301房", " 301 房 "})
    void acceptsResidentRoomNumberWithOrWithoutRoomSuffix(String roomNumber) throws Exception {
        Resident custom = new Resident("R009", "測試", "A 棟", roomNumber);
        assertNull(RepairValidator.validate(custom, draft("A 棟", "301 房", null)));
    }

    @Test
    void rejectsMissingPhotoAndDirectory() {
        for (Path path : new Path[] {temporary.resolve("missing.png"), temporary}) {
            assertThrows(ValidationException.class,
                    () -> RepairValidator.validate(resident, draft("A 棟", "301 房", path)));
        }
    }

    private RepairDraft draft(String building, String location, Path photo) {
        return new RepairDraft(building, location, "冷氣", "運轉十分鐘仍無冷風", photo);
    }

    private Path image(String format, String fileName, int width, int height) throws Exception {
        Path path = temporary.resolve(fileName);
        assertTrue(ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB),
                format, path.toFile()));
        return path;
    }
}
