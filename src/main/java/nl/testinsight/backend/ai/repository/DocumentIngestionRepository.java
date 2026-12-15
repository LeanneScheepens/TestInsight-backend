package nl.testinsight.backend.ai.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;


@Repository
public class DocumentIngestionRepository {

    // Executes SQL queries directly against the PostgreSQL database
    private final JdbcTemplate jdbcTemplate;

    // Spring injects JdbcTemplate to execute SQL queries directly,
    // because the vector_store table has no corresponding JPA entity it needs to be done with jdbc and not like the other repositories.
    public DocumentIngestionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Prevent duplicate embeddings.
    public boolean isFileAlreadyProcessed(Long applicationId,
                                          String filePath,
                                          String fileHash) {

        // Checks whether a fully processed file version already exists in the vector store.
        // To prevent unnecessary embedding generation.
        String sql = """
            SELECT EXISTS (
                SELECT 1
                FROM vector_store
                WHERE metadata ->> 'applicationId' = ?
                  AND metadata ->> 'filePath' = ?
                  AND metadata ->> 'fileHash' = ?
                  AND embedding IS NOT NULL
                GROUP BY metadata ->> 'parent_document_id',
                         metadata ->> 'total_chunks'
                HAVING COUNT(DISTINCT metadata ->> 'chunk_index')
                       = (metadata ->> 'total_chunks')::integer
            )
            """;
        return Boolean.TRUE.equals(
                jdbcTemplate.queryForObject(
                        sql,
                        Boolean.class,
                        applicationId.toString(),
                        filePath,
                        fileHash
                )
        );
    }
}