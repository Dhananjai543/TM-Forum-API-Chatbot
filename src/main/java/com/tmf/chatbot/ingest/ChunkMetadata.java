package com.tmf.chatbot.ingest;

/**
 * Metadata keys stored on every chunk; later stories filter on {@link #TMF} and {@link #VERSION}.
 */
public final class ChunkMetadata {

    public static final String TMF = "tmf";
    public static final String VERSION = "version";
    public static final String TYPE = "type";
    public static final String NAME = "name";
    public static final String SOURCE = "source";
    public static final String TITLE = "title";
    public static final String PART = "part";

    private ChunkMetadata() {
    }
}
