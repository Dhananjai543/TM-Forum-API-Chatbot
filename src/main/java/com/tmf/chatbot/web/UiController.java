package com.tmf.chatbot.web;

import com.tmf.chatbot.chat.ChatRequest;
import com.tmf.chatbot.chat.ChatResponse;
import com.tmf.chatbot.chat.ChatService;
import com.tmf.chatbot.ingest.IngestionManifestRepository;
import com.tmf.chatbot.ingest.ManifestEntry;
import com.tmf.chatbot.rag.NoContextGuardAdvisor;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import software.amazon.awssdk.core.exception.SdkException;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Controller
public class UiController {

    private static final Logger log = LoggerFactory.getLogger(UiController.class);

    private final ChatService chatService;
    private final IngestionManifestRepository manifest;
    private final MarkdownRenderer markdown;
    private final Validator validator;

    public UiController(ChatService chatService, IngestionManifestRepository manifest, MarkdownRenderer markdown,
                        Validator validator) {
        this.chatService = chatService;
        this.manifest = manifest;
        this.markdown = markdown;
        this.validator = validator;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("conversationId", UUID.randomUUID().toString());
        List<ManifestEntry> apis;
        try {
            apis = manifest.findAll();
        } catch (DataAccessException e) {
            log.warn("Could not load ingested APIs: {}", e.getMessage());
            apis = List.of();
            model.addAttribute("dbDown", true);
        }
        model.addAttribute("apis", apis);
        return "index";
    }

    @PostMapping("/ui/chat")
    public String chat(@RequestParam(defaultValue = "") String question,
                       @RequestParam(required = false) String conversationId,
                       @RequestParam(defaultValue = "") String scope,
                       Model model) {
        String[] parts = scope.split("\\|", 2);
        String tmf = parts[0].isBlank() ? null : parts[0];
        String version = parts.length > 1 && !parts[1].isBlank() ? parts[1] : null;
        ChatRequest request = new ChatRequest(question.strip(), tmf, version, conversationId);

        Set<ConstraintViolation<ChatRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            return error(model, violations.iterator().next().getMessage(), null);
        }

        try {
            ChatResponse response = chatService.ask(request);
            model.addAttribute("answerHtml", markdown.toHtml(response.answer()));
            model.addAttribute("unknown", NoContextGuardAdvisor.I_DONT_KNOW.equals(response.answer()));
            model.addAttribute("sources", response.sources());
            return "fragments/message :: answer";
        } catch (DataAccessException e) {
            log.error("Database error while answering", e);
            return error(model, "Can't reach the vector database.", "Check that the pgvector container is running.");
        } catch (SdkException e) {
            log.error("Bedrock error while answering", e);
            return error(model, "Amazon Bedrock request failed.",
                    "Check AWS credentials, region and model access, then try again.");
        } catch (RuntimeException e) {
            log.error("Unexpected error while answering", e);
            return error(model, "Something went wrong while answering.", "Try again in a moment.");
        }
    }

    private static String error(Model model, String message, String hint) {
        model.addAttribute("message", message);
        model.addAttribute("hint", hint);
        return "fragments/message :: error";
    }
}
