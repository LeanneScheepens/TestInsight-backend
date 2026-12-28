package nl.testinsight.backend.common.ai.service.ingestion;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Generates SHA-256 hashes to identify source file versions
 * and detect changes in content.
 */
@Service
public class FileHashService {

    private static final String HASH_ALGORITHM = "SHA-256";

    /**
     * Generates the file hash. Even a change in whitespace
     * can produce a different hash.
     */
    public String generateFileHash(String content) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance(HASH_ALGORITHM);

            byte[] hash = digest.digest(
                    content.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    HASH_ALGORITHM + " is not available", e
            );
        }
    }

    // Calculates an SHA-256 hash for textual content.
    public String calculateHash(String content) {
        return generateFileHash(content);
    }
}