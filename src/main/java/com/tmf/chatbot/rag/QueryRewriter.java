package com.tmf.chatbot.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Turns a follow-up such as "What are its mandatory fields?" into a standalone question using the conversation,
 * because vector search only sees the text it is given.
 */
@Component
public class QueryRewriter {

    private static final Logger log = LoggerFactory.getLogger(QueryRewriter.class);
    private static final int HISTORY_MESSAGES = 6;
    private static final int MAX_MESSAGE_CHARS = 600;
    private static final int MAX_REWRITE_CHARS = 500;

    private final ChatClient chatClient;
    private final String template;

    @Autowired
    public QueryRewriter(ChatModel chatModel, @Value("classpath:prompts/rewrite.st") Resource prompt) {
        this(ChatClient.create(chatModel), prompt);
    }

    public QueryRewriter(ChatClient chatClient, Resource prompt) {
        this.chatClient = chatClient;
        try {
            this.template = prompt.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read rewrite prompt", e);
        }
    }

    public String rewrite(String question, List<Message> history) {
        List<Message> recent = history.stream()
                .filter(m -> m.getMessageType() == MessageType.USER || m.getMessageType() == MessageType.ASSISTANT)
                .toList();
        if (recent.isEmpty()) {
            return question;
        }
        recent = recent.subList(Math.max(0, recent.size() - HISTORY_MESSAGES), recent.size());
        String transcript = recent.stream()
                .map(m -> (m.getMessageType() == MessageType.USER ? "User: " : "Assistant: ") + truncate(m.getText()))
                .collect(Collectors.joining("\n"));

        String rewritten;
        try {
            rewritten = chatClient.prompt()
                    .user(u -> u.text(template).param("history", transcript).param("question", question))
                    .call()
                    .content();
        } catch (RuntimeException e) {
            log.warn("Query rewrite failed, using the original question: {}", e.getMessage());
            return question;
        }

        String cleaned = rewritten == null ? "" : rewritten.strip().replaceAll("\\s+", " ");
        if (cleaned.isEmpty() || cleaned.length() > MAX_REWRITE_CHARS) {
            return question;
        }
        log.info("Rewrote follow-up \"{}\" -> \"{}\"", question, cleaned);
        return cleaned;
    }

    private static String truncate(String text) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").strip();
        return oneLine.length() <= MAX_MESSAGE_CHARS ? oneLine : oneLine.substring(0, MAX_MESSAGE_CHARS) + "...";
    }
}
