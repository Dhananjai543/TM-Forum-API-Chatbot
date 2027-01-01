package com.tmf.chatbot.chat;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(@NotBlank(message = "question must not be blank") String question) {
}
