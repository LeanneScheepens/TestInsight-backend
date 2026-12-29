package nl.testinsight.backend.common.core.service;

import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

@Service
public class SourceCodeLinkService {

    /**
     * Generates a GitHub source code link for a specific
     * commit, file and optional line range.
     */
    public String generateLink(
            String repositoryUrl,
            String commitHash,
            String filePath,
            Integer startLine,
            Integer endLine
    ) {
        if (repositoryUrl == null || repositoryUrl.isBlank()
                || commitHash == null
                || !commitHash.matches("[a-fA-F0-9]{40}")
                || filePath == null || filePath.isBlank()) {
            return null;
        }

        String normalizedUrl = repositoryUrl
                .replaceAll("/+$", "")
                .replaceFirst("\\.git$", "");

        String encodedPath = UriUtils.encodePath(
                filePath, StandardCharsets.UTF_8
        );

        String link = normalizedUrl
                + "/blob/" + commitHash
                + "/" + encodedPath;

        if (startLine != null && startLine > 0) {
            link += "#L" + startLine;

            if (endLine != null && endLine > startLine) {
                link += "-L" + endLine;
            }
        }

        return link;
    }
}