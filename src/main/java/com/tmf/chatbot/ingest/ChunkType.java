package com.tmf.chatbot.ingest;

public enum ChunkType {
    ENDPOINT("endpoint"),
    SCHEMA("schema");

    private final String value;

    ChunkType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
