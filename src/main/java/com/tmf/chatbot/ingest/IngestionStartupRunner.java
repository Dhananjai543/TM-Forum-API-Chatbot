package com.tmf.chatbot.ingest;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.ingest", name = "on-startup", havingValue = "true")
public class IngestionStartupRunner implements ApplicationRunner {

    private final IngestionService ingestionService;

    public IngestionStartupRunner(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @Override
    public void run(ApplicationArguments args) {
        ingestionService.ingestAll(false);
    }
}
