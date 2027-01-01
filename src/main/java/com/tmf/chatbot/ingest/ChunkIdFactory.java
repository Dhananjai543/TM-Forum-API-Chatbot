package com.tmf.chatbot.ingest;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Chunk IDs must be stable across runs: PgVectorStore upserts on id, which is what keeps re-ingestion duplicate-free.
 */
public final class ChunkIdFactory {

    private ChunkIdFactory() {
    }

    public static String idFor(String tmf, String version, ChunkType type, String name, int part) {
        String key = String.join("|", tmf, version, type.value(), name, Integer.toString(part));
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
