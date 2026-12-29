package nl.testinsight.backend.common.core.service;

import nl.testinsight.backend.common.core.entity.ApplicationEntity;
import nl.testinsight.backend.common.core.exception.ApplicationNotFoundException;
import nl.testinsight.backend.common.core.repository.ApplicationRepository;
import nl.testinsight.backend.common.core.validator.RepositoryUrlValidator;
import org.springframework.stereotype.Service;


@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final RepositoryUrlValidator repositoryUrlValidator;

    // Constructor injection
    public ApplicationService(ApplicationRepository applicationRepository,
                              RepositoryUrlValidator repositoryUrlValidator) {
        this.applicationRepository = applicationRepository;
        this.repositoryUrlValidator = repositoryUrlValidator;
    }

    public ApplicationEntity findOrCreateApplication(String applicationName) {

        if (applicationName == null || applicationName.isBlank()) {
            throw new IllegalArgumentException(
                    "Application name is required"
            );
        }

        return applicationRepository
                .findByName(applicationName)
                .orElseGet(() -> {

                    ApplicationEntity applicationEntity =
                            new ApplicationEntity(applicationName);

                    return applicationRepository.save(applicationEntity);
                });
    }

    /**
     * Retrieves the application by name or throws an exception if it does not exist.
     */
    public ApplicationEntity getApplication(String applicationName) {

        return applicationRepository
                .findByName(applicationName)
                .orElseThrow(() ->
                        new ApplicationNotFoundException(applicationName)
                );
    }

    public ApplicationEntity getApplicationAndSaveRepositoryUrlIfAbsent(String repositoryUrl,String applicationName){

    ApplicationEntity application = getApplication(applicationName);

    repositoryUrlValidator.validateRepositoryUrl(repositoryUrl);

    if(application.getRepositoryUrl() == null
            || application.getRepositoryUrl().isBlank()){
        application.setRepositoryUrl(repositoryUrl);
        return applicationRepository.save(application);
    }
        return application;
    }


}
