package com.tmf.chatbot.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * {@code tmf} and {@code version} are optional; when omitted they are inferred from the question.
 * {@code conversationId} is optional; omit it to start a new conversation and reuse the returned one for follow-ups.
 */
public record ChatRequest(
        @NotBlank(message = "question must not be blank") String question,
        @Pattern(regexp = "(?i)(TMF)?[\\s_-]?\\d{3}", message = "tmf must look like TMF622") String tmf,
        @Pattern(regexp = "[0-9A-Za-z.\\-]{1,32}", message = "version must look like 4.0.0") String version,
        @Pattern(regexp = "[0-9A-Za-z\\-]{1,36}", message = "conversationId must be up to 36 letters, digits or '-'")
        String conversationId) {

    public ChatRequest(String question) {
        this(question, null, null, null);
    }

    public ChatRequest(String question, String tmf, String version) {
        this(question, tmf, version, null);
    }
}
