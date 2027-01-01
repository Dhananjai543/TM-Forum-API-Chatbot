package com.tmf.chatbot.rag;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.List;

/**
 * Must run after {@link QuestionAnswerAdvisor}: when retrieval found nothing, answers "I don't know"
 * without calling the model, so out-of-scope questions are deterministic and cost nothing.
 */
public class NoContextGuardAdvisor implements CallAdvisor {

    public static final String I_DONT_KNOW = "I don't know based on the TM Forum specifications loaded.";

    private final int order;

    public NoContextGuardAdvisor(int order) {
        this.order = order;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        if (request.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS) instanceof List<?> docs && !docs.isEmpty()) {
            return chain.nextCall(request);
        }
        ChatResponse unknown = ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage(I_DONT_KNOW))))
                .build();
        return ChatClientResponse.builder().chatResponse(unknown).context(request.context()).build();
    }

    @Override
    public String getName() {
        return "NoContextGuardAdvisor";
    }

    @Override
    public int getOrder() {
        return order;
    }
}
