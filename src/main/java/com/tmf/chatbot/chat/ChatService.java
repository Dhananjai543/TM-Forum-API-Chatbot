package com.tmf.chatbot.chat;

import com.tmf.chatbot.rag.SearchScope;
import com.tmf.chatbot.rag.TmfFilterResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final ChatClient chatClient;
    private final TmfFilterResolver filterResolver;

    public ChatService(ChatClient chatClient, TmfFilterResolver filterResolver) {
        this.chatClient = chatClient;
        this.filterResolver = filterResolver;
    }

    public ChatResponse ask(ChatRequest request) {
        SearchScope scope = filterResolver.resolve(request.question(), request.tmf(), request.version());
        String filter = scope.toFilterExpression();
        log.info("Question scope: {}", filter == null ? "all APIs" : filter);

        ChatClientResponse response = chatClient.prompt()
                .user(request.question())
                .advisors(a -> {
                    if (filter != null) {
                        a.param(QuestionAnswerAdvisor.FILTER_EXPRESSION, filter);
                    }
                })
                .call()
                .chatClientResponse();

        String answer = answerText(response);
        List<Document> documents = retrievedDocuments(response);
        if (documents.isEmpty()) {
            log.info("No chunks above the similarity threshold for scope {}", filter == null ? "all APIs" : filter);
            return ChatResponse.unknown();
        }
        log.info("Retrieved {} chunks: {}", documents.size(), documents.stream()
                .map(d -> "%s %s [%s] score=%.3f".formatted(d.getMetadata().get("tmf"), d.getMetadata().get("version"),
                        d.getMetadata().get("name"), d.getScore() == null ? 0.0 : d.getScore()))
                .toList());
        if (answer.isBlank() || isIDontKnow(answer)) {
            log.info("Model answered \"I don't know\" despite retrieved chunks");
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
