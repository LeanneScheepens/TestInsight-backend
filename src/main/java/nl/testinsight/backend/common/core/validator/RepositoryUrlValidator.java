package nl.testinsight.backend.common.core.validator;

import org.springframework.stereotype.Component;

import java.net.URI;

@Component
public class RepositoryUrlValidator {

    public void validateRepositoryUrl(String repositoryUrl) {

        if (repositoryUrl == null || repositoryUrl.isBlank()) {
            throw new IllegalArgumentException("Repository URL cannot be empty");
        }

        if (repositoryUrl.length() > 255) {
            throw new IllegalArgumentException("Repository URL is too long");
        }

        URI uri = URI.create(repositoryUrl);

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("Repository URL must use HTTPS");
        }

        if (!"github.com".equalsIgnoreCase(uri.getHost())) {
            throw new IllegalArgumentException("Unsupported repository host");
        }

        if (uri.getPath() == null
                || !uri.getPath().matches("/[a-zA-Z0-9-]+/[a-zA-Z0-9._-]+/?")) {
            throw new IllegalArgumentException("Invalid repository path");
        }

        if (uri.getQuery() != null
                || uri.getFragment() != null
                || uri.getUserInfo() != null
                || uri.getPort() != -1) {
            throw new IllegalArgumentException("Invalid repository URL");
        }
    }
}