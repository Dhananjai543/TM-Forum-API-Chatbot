package com.tmf.chatbot.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public ChatResponse ask(String question) {
        String answer = chatClient.prompt()
                .user(question)
                .call()
                .content();
        return new ChatResponse(answer == null ? "" : answer);
    }
}
