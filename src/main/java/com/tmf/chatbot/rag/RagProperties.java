package com.tmf.chatbot.rag;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.rag")
public record RagProperties(
        @DefaultValue("6") int topK,
        @DefaultValue("0.3") double similarityThreshold) {
}
