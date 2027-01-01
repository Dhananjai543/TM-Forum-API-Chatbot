package com.tmf.chatbot.chat;

import com.tmf.chatbot.rag.NoContextGuardAdvisor;

import java.util.List;

public record ChatResponse(String answer, List<SourceRef> sources) {

    public static ChatResponse unknown() {
        return new ChatResponse(NoContextGuardAdvisor.I_DONT_KNOW, List.of());
    }
}
