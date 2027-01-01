package com.tmf.chatbot.rag;

import com.tmf.chatbot.ingest.ChunkMetadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Which TMF APIs (and versions) a question is restricted to. A null version means "any version of that API".
 * Values are validated by {@link TmfFilterResolver}, so they are safe to embed in the filter text.
 */
public record SearchScope(Map<String, String> versionsByTmf, String versionOnly) {

    public static SearchScope unrestricted() {
        return new SearchScope(Map.of(), null);
    }

    public boolean isUnrestricted() {
        return versionsByTmf.isEmpty() && versionOnly == null;
    }

    /**
     * Spring AI portable filter syntax, e.g. {@code (tmf == 'TMF622' && version == '4.0.0')}; null when unrestricted.
     */
    public String toFilterExpression() {
        if (versionsByTmf.isEmpty()) {
            return versionOnly == null ? null : eq(ChunkMetadata.VERSION, versionOnly);
        }
        List<String> clauses = new ArrayList<>();
        versionsByTmf.forEach((tmf, version) -> clauses.add(version == null
                ? eq(ChunkMetadata.TMF, tmf)
                : "(" + eq(ChunkMetadata.TMF, tmf) + " && " + eq(ChunkMetadata.VERSION, version) + ")"));
        return String.join(" || ", clauses);
    }

    private static String eq(String key, String value) {
        return key + " == '" + value + "'";
    }
}
