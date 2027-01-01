package com.tmf.chatbot.config;

import com.tmf.chatbot.rag.NoContextGuardAdvisor;
import com.tmf.chatbot.rag.RagProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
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

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, QuestionAnswerAdvisor questionAnswerAdvisor,
                          @Value("classpath:prompts/system.st") Resource systemPrompt) {
        return builder
                .defaultSystem(systemPrompt)
                .defaultAdvisors(questionAnswerAdvisor, new NoContextGuardAdvisor(QA_ADVISOR_ORDER + 1))
                .build();
    }
}
