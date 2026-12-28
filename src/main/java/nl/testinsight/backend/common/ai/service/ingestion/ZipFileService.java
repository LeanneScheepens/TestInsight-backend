package nl.testinsight.backend.common.ai.service.ingestion;

import nl.testinsight.backend.common.core.exception.ZipLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Reads and validates ZIP archives and provides supported source files
 * to the document ingestion process.
 */
@Service
public class ZipFileService {

    private final int maxFileSize;
    private final int maxTotalSize;
    private final int maxZipEntries;

    private final SourceFileService sourceFileService;

    public ZipFileService(
            SourceFileService sourceFileService,
            @Value("${app.ingestion.zip.max-file-size}") int maxFileSize,
            @Value("${app.ingestion.zip.max-total-size}") int maxTotalSize,
            @Value("${app.ingestion.zip.max-entries}") int maxZipEntries
    ) {
        this.sourceFileService = sourceFileService;
        this.maxFileSize = maxFileSize;
        this.maxTotalSize = maxTotalSize;
        this.maxZipEntries = maxZipEntries;
    }

    /**
     * Reads, validates and processes supported files from a ZIP archive.
     */
    public void processSourceZip(
            Path zipFilePath,
            BiConsumer<Path, String> onFileRead
    ) throws IOException {

        int totalSize = 0;

        try (ZipFile zipFile = new ZipFile(zipFilePath.toFile())) {

            validateEntryCount(zipFile);

            var entries = zipFile.entries();

            while (entries.hasMoreElements()) {

                ZipEntry entry = entries.nextElement();

                if (entry.isDirectory()) {
                    continue;
                }

                Path filePath = validateFilePath(entry);

                if (!sourceFileService.isSupportedSourceFile(filePath)) {
                    continue;
                }

                byte[] bytes = readFileContent(zipFile, entry);

                totalSize += bytes.length;

                validateTotalSize(totalSize);

                String content = new String(bytes, StandardCharsets.UTF_8);

                onFileRead.accept(filePath, content);
            }
        }
    }

    /**
     * Validates that the ZIP archive does not exceed the maximum
     * number of allowed entries.
     */
    private void validateEntryCount(ZipFile zipFile)
        throws ZipLimitExceededException {

        if (zipFile.size() > maxZipEntries) {
            throw new ZipLimitExceededException(
                    "ZIP contains too many entries"
            );
        }
    }

    /**
     * Validates and normalizes the file path of a ZIP entry
     * to prevent invalid or unsafe paths.
     */
    private Path validateFilePath(ZipEntry entry) throws ZipException {

        String entryName = entry.getName().replace('\\', '/');

        try {
            Path filePath = Path.of(entryName).normalize();

            if (filePath.isAbsolute()
                    || filePath.startsWith("..")
                    || entryName.startsWith("/")
                    || entryName.matches("^[a-zA-Z]:.*")) {

                throw new ZipException("Invalid ZIP entry: " + entryName);
            }

            return filePath;

        } catch (InvalidPathException exception) {
            ZipException zipException =
                    new ZipException("Invalid ZIP entry: " + entryName);

            zipException.initCause(exception);

            throw zipException;
        }
    }

    /**
     * Reads the content of a ZIP entry and validates
     * that the individual file size is not exceeded.
     */
    private byte[] readFileContent(ZipFile zipFile, ZipEntry entry)
            throws IOException {

        try (InputStream inputStream = zipFile.getInputStream(entry)) {

            byte[] bytes = inputStream.readNBytes(maxFileSize + 1);

            if (bytes.length > maxFileSize) {
                throw new ZipLimitExceededException(
                        "File exceeds maximum size: " + entry.getName()
                );
            }

            return bytes;
        }
    }

    /**
     * Validates that the total size of the extracted source files
     * does not exceed the maximum allowed size.
     */
    private void validateTotalSize(int totalSize)
            throws ZipLimitExceededException {

        if (totalSize > maxTotalSize) {
            throw new ZipLimitExceededException(
                    "ZIP exceeds maximum extracted size"
            );
        }
    }
}