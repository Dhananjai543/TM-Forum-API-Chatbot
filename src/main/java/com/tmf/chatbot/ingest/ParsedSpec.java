package com.tmf.chatbot.ingest;

import org.springframework.ai.document.Document;

import java.util.List;

public record ParsedSpec(String tmf, String version, String title, String source, List<Document> chunks) {
}
