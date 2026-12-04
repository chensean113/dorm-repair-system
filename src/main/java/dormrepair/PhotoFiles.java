package dormrepair;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

public final class PhotoFiles {
    public static final int MAX_BYTES = 5 * 1024 * 1024;

    public record Content(String fileName, String extension, byte[] bytes, BufferedImage preview) {
    }

    private PhotoFiles() {
    }

    public static Content load(Path path) throws IOException {
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("照片檔案不存在或不是一般檔案。");
        }
        String fileName = path.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (extension.equals("jpeg")) {
            extension = "jpg";
        }
        if (!extension.equals("jpg") && !extension.equals("png")) {
            throw new IOException("照片僅接受 JPG／JPEG／PNG 格式。");
        }

        byte[] bytes;
        try (InputStream source = Files.newInputStream(path)) {
            bytes = source.readNBytes(MAX_BYTES + 1);
        }
        if (bytes.length > MAX_BYTES) {
            throw new IOException("照片檔案大小不可超過 5 MB。");
        }

        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("照片內容無法解碼，請選擇完整的 JPG 或 PNG 圖片。");
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                String actualExtension = format.equals("jpeg") ? "jpg" : format;
                if (!extension.equals(actualExtension)) {
                    throw new IOException("照片副檔名與實際內容格式不一致。");
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new IOException("照片尺寸無效。");
                }
                int sample = Math.max(1, (int) Math.ceil(Math.max(width / 900.0, height / 600.0)));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(sample, sample, 0, 0);
                BufferedImage preview = reader.read(0, param);
                if (preview == null) {
                    throw new IOException("照片內容無法解碼。");
                }
                return new Content(fileName, extension, bytes, preview);
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException exception) {
            throw new IOException("照片內容無法解碼。", exception);
        }
    }
}
