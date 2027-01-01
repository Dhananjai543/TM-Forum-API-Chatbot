package com.tmf.chatbot.chat;

import com.tmf.chatbot.ingest.ChunkMetadata;
import org.springframework.ai.document.Document;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One TM Forum endpoint or schema that was used to ground an answer.
 */
public record SourceRef(String tmf, String version, String type, String name, String source, Double score) {

    public static List<SourceRef> from(List<Document> documents) {
        Map<String, SourceRef> unique = new LinkedHashMap<>();
        for (Document doc : documents) {
            SourceRef ref = of(doc);
            String key = String.join("|", ref.tmf(), ref.version(), ref.type(), ref.name());
            unique.merge(key, ref, (a, b) -> scoreOf(b) > scoreOf(a) ? b : a);
        }
        return unique.values().stream()
                .sorted(Comparator.comparingDouble(SourceRef::scoreOf).reversed())
                .toList();
    }

    private static SourceRef of(Document doc) {
        Map<String, Object> m = doc.getMetadata();
        return new SourceRef(
                str(m, ChunkMetadata.TMF),
                str(m, ChunkMetadata.VERSION),
                str(m, ChunkMetadata.TYPE),
                str(m, ChunkMetadata.NAME),
                str(m, ChunkMetadata.SOURCE),
                doc.getScore());
    }

    private static String str(Map<String, Object> metadata, String key) {
        Object value = metadata.get(key);
        return value == null ? "" : value.toString();
    }

    private static double scoreOf(SourceRef ref) {
        return ref.score() == null ? 0.0 : ref.score();
    }
}
