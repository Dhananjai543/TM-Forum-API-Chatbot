CREATE TABLE IF NOT EXISTS ingestion_manifest (
    tmf          VARCHAR(16)  NOT NULL,
    version      VARCHAR(32)  NOT NULL,
    source       VARCHAR(255) NOT NULL,
    file_sha256  CHAR(64)     NOT NULL,
    chunk_count  INT          NOT NULL,
    ingested_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (tmf, version)
);
