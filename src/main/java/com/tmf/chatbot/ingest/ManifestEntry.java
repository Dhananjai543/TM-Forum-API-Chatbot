package com.tmf.chatbot.ingest;

public record ManifestEntry(String tmf, String version, String source, int chunkCount) {
}
