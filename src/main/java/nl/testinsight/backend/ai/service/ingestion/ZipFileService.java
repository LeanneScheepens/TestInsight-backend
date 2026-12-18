package nl.testinsight.backend.ai.service.ingestion;

import nl.testinsight.backend.common.exception.ZipLimitExceededException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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

    // Allow up to 1 MiB per supported file and 10 MiB in total after decompression.
    private static final int MAX_FILE_SIZE = 1024 * 1024;
    private static final int MAX_TOTAL_SIZE = 10 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 1000;

    private final SourceFileService sourceFileService;

    public ZipFileService(SourceFileService sourceFileService) {
        this.sourceFileService = sourceFileService;
    }

    /**
     * Finds supported files in the ZIP without reading their content.
     */
    public List<Path> findSourceFilesInZip(Path zipFilePath)
            throws IOException {

        try (ZipFile zipFile = new ZipFile(zipFilePath.toFile())) {

            validateEntryCount(zipFile);

            List<Path> sourceFiles = new ArrayList<>();
            var entries = zipFile.entries();

            while (entries.hasMoreElements()) {

                ZipEntry entry = entries.nextElement();

                if (entry.isDirectory()) {
                    continue;
                }

                Path filePath = validateFilePath(entry);

                if (sourceFileService.isSupportedSourceFile(filePath)) {
                    sourceFiles.add(filePath);
                }
            }

            return sourceFiles.stream()
                    .sorted()
                    .toList();
        }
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

        if (zipFile.size() > MAX_ZIP_ENTRIES) {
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

                throw new ZipException(
                        "Invalid ZIP entry: " + entry.getName()
                );
            }

            return filePath;

        } catch (InvalidPathException e) {
            throw new ZipException(
                    "Invalid ZIP entry: " + entry.getName()
            );
        }
    }

    /**
     * Reads the content of a ZIP entry and validates
     * that the individual file size is not exceeded.
     */
    private byte[] readFileContent(ZipFile zipFile, ZipEntry entry)
            throws IOException {

        try (InputStream inputStream = zipFile.getInputStream(entry)) {

            byte[] bytes = inputStream.readNBytes(MAX_FILE_SIZE + 1);

            if (bytes.length > MAX_FILE_SIZE) {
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
    throws ZipLimitExceededException
    {

        if (totalSize > MAX_TOTAL_SIZE) {
            throw new ZipLimitExceededException(
                    "ZIP exceeds maximum extracted size"
            );
        }
    }
}