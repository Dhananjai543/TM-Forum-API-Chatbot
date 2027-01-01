package com.tmf.chatbot.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public ChatResponse ask(String question) {
        ChatClientResponse response = chatClient.prompt()
                .user(question)
                .call()
                .chatClientResponse();

        String answer = answerText(response);
        List<Document> documents = retrievedDocuments(response);
        if (documents.isEmpty() || answer.isBlank() || isIDontKnow(answer)) {
            return ChatResponse.unknown();
        }
        return new ChatResponse(answer, SourceRef.from(documents));
    }

    private static String answerText(ChatClientResponse response) {
        if (response.chatResponse() == null || response.chatResponse().getResult() == null) {
            return "";
        }
        String text = response.chatResponse().getResult().getOutput().getText();
        return text == null ? "" : text.trim();
    }

    private static List<Document> retrievedDocuments(ChatClientResponse response) {
        if (response.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS) instanceof List<?> docs) {
            return docs.stream().filter(Document.class::isInstance).map(Document.class::cast).toList();
        }
        return List.of();
    }

    private static boolean isIDontKnow(String answer) {
        return answer.toLowerCase(Locale.ROOT).replace('\u2019', '\'').startsWith("i don't know");
    }
}
