package nl.testinsight.backend.common.core.repository;

import nl.testinsight.backend.common.core.entity.TestRawDataEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RawDataRepository
        extends JpaRepository<TestRawDataEntity, Integer> {
}
