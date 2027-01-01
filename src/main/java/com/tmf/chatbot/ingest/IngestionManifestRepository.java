package com.tmf.chatbot.ingest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Repository
public class IngestionManifestRepository {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final JdbcClient jdbc;
    private final String vectorTable;

    public IngestionManifestRepository(
            JdbcClient jdbc,
            @Value("${spring.ai.vectorstore.pgvector.schema-name:public}") String vectorSchema,
            @Value("${spring.ai.vectorstore.pgvector.table-name:vector_store}") String vectorTable) {
        if (!SAFE_IDENTIFIER.matcher(vectorSchema).matches() || !SAFE_IDENTIFIER.matcher(vectorTable).matches()) {
            throw new IllegalArgumentException("Invalid pgvector schema/table name");
        }
        this.jdbc = jdbc;
        this.vectorTable = vectorSchema + "." + vectorTable;
    }

    public Optional<String> findSha(String tmf, String version) {
        return jdbc.sql("SELECT file_sha256 FROM ingestion_manifest WHERE tmf = ? AND version = ?")
                .params(tmf, version)
                .query(String.class)
                .optional();
    }

    public List<ManifestEntry> findAll() {
        return jdbc.sql("SELECT tmf, version, source, chunk_count FROM ingestion_manifest ORDER BY tmf, version")
                .query((rs, i) -> new ManifestEntry(
                        rs.getString("tmf"), rs.getString("version"), rs.getString("source"), rs.getInt("chunk_count")))
                .list();
    }

    public List<String> findVersions(String tmf) {
        return jdbc.sql("SELECT version FROM ingestion_manifest WHERE tmf = ?")
                .params(tmf)
                .query(String.class)
                .list();
    }

    public void upsert(String tmf, String version, String source, String sha256, int chunkCount) {
        jdbc.sql("""
                        INSERT INTO ingestion_manifest (tmf, version, source, file_sha256, chunk_count, ingested_at)
                        VALUES (?, ?, ?, ?, ?, now())
                        ON CONFLICT (tmf, version) DO UPDATE SET
                            source = EXCLUDED.source,
                            file_sha256 = EXCLUDED.file_sha256,
                            chunk_count = EXCLUDED.chunk_count,
                            ingested_at = now()
                        """)
                .params(tmf, version, source, sha256, chunkCount)
                .update();
    }

    public long countChunks(String tmf, String version) {
        return jdbc.sql("SELECT count(*) FROM " + vectorTable
                        + " WHERE metadata->>'tmf' = ? AND metadata->>'version' = ?")
                .params(tmf, version)
                .query(Long.class)
                .single();
    }
}
