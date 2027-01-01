package com.tmf.chatbot.config;

import com.tmf.chatbot.rag.NoContextGuardAdvisor;
import com.tmf.chatbot.rag.RagProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration
public class AiConfig {

    private static final int QA_ADVISOR_ORDER = 0;

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository repository,
                                 @Value("${app.chat.memory.max-messages:20}") int maxMessages) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(maxMessages)
                .build();
    }

    @Bean
    public QuestionAnswerAdvisor questionAnswerAdvisor(VectorStore vectorStore, RagProperties rag,
                                                       @Value("classpath:prompts/rag.st") Resource ragPrompt) {
        return QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder()
                        .topK(rag.topK())
                        .similarityThreshold(rag.similarityThreshold())
                        .build())
                .promptTemplate(new PromptTemplate(ragPrompt))
                .order(QA_ADVISOR_ORDER)
                .build();
    }

    /**
     * The memory advisor runs first (its default order is far higher precedence than 0), so history is stored
     * before the RAG advisor stuffs retrieved excerpts into the user message.
     */
    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, QuestionAnswerAdvisor questionAnswerAdvisor,
                                 ChatMemory chatMemory,
                                 @Value("classpath:prompts/system.st") Resource systemPrompt) {
        return builder
                .defaultSystem(systemPrompt)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        questionAnswerAdvisor,
                        new NoContextGuardAdvisor(QA_ADVISOR_ORDER + 1))
                .build();
    }
}
