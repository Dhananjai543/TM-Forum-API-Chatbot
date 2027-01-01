package com.tmf.chatbot.ingest;

public record IngestionResult(String source, String tmf, String version, Status status, int chunks) {

    public enum Status {
        INGESTED,
        SKIPPED_UNCHANGED
    }
}
