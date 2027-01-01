package com.tmf.chatbot.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

@ConfigurationProperties("app.ingest")
public record IngestionProperties(
        @DefaultValue({"file:specs/*.json", "file:specs/*.yaml", "file:specs/*.yml"}) List<String> locations,
        @DefaultValue("false") boolean onStartup,
        @DefaultValue("6000") int maxChunkChars) {
}
