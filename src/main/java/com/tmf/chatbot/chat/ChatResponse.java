package com.tmf.chatbot.chat;

import com.tmf.chatbot.rag.NoContextGuardAdvisor;

import java.util.List;

public record ChatResponse(String conversationId, String answer, List<SourceRef> sources) {

    public static ChatResponse unknown(String conversationId) {
        return new ChatResponse(conversationId, NoContextGuardAdvisor.I_DONT_KNOW, List.of());
    }
}
