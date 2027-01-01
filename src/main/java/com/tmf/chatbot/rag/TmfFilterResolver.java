package com.tmf.chatbot.rag;

import com.tmf.chatbot.ingest.IngestionManifestRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides which API/version a question is about: explicit request fields win, then TMF numbers in the question.
 * Without a version, the newest ingested version is used so answers never mix versions of one API.
 */
@Component
public class TmfFilterResolver {

    private static final Pattern TMF_IN_TEXT = Pattern.compile("\\bTMF[\\s_-]?(\\d{3})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TMF_FIELD = Pattern.compile("(?i)(?:TMF)?[\\s_-]?(\\d{3})");
    private static final Pattern VERSION_IN_TEXT =
            Pattern.compile("\\b(?:v|version\\s*)(\\d+(?:\\.\\d+){1,3})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SAFE_VERSION = Pattern.compile("[0-9A-Za-z.\\-]{1,32}");

    private final IngestionManifestRepository manifest;

    public TmfFilterResolver(IngestionManifestRepository manifest) {
        this.manifest = manifest;
    }

    public SearchScope resolve(String question, String tmf, String version) {
        String explicitVersion = normalizeVersion(version);
        Set<String> tmfs = new LinkedHashSet<>();
        if (tmf != null && !tmf.isBlank()) {
            tmfs.add(normalizeTmf(tmf));
        } else {
            Matcher matcher = TMF_IN_TEXT.matcher(question == null ? "" : question);
            while (matcher.find()) {
                tmfs.add("TMF" + matcher.group(1));
            }
        }

        if (tmfs.isEmpty()) {
            return explicitVersion == null ? SearchScope.unrestricted() : new SearchScope(Map.of(), explicitVersion);
        }

        String requestedVersion = explicitVersion;
        if (requestedVersion == null && tmfs.size() == 1) {
            requestedVersion = versionInQuestion(question);
        }

        Map<String, String> versionsByTmf = new LinkedHashMap<>();
        for (String t : tmfs) {
            versionsByTmf.put(t, requestedVersion != null && tmfs.size() == 1 ? requestedVersion : latestVersion(t));
        }
        return new SearchScope(versionsByTmf, null);
    }

    private String latestVersion(String tmf) {
        List<String> versions = manifest.findVersions(tmf);
        return versions.stream()
                .filter(v -> SAFE_VERSION.matcher(v).matches())
                .max(VERSION_ORDER)
                .orElse(null);
    }

    private static String versionInQuestion(String question) {
        Matcher matcher = VERSION_IN_TEXT.matcher(question == null ? "" : question);
        return matcher.find() ? matcher.group(1) : null;
    }

    static String normalizeTmf(String tmf) {
        Matcher matcher = TMF_FIELD.matcher(tmf.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid TMF number: " + tmf);
        }
        return "TMF" + matcher.group(1);
    }

    private static String normalizeVersion(String version) {
        if (version == null || version.isBlank()) {
            return null;
        }
        String trimmed = version.trim();
        if (!SAFE_VERSION.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Invalid version: " + version);
        }
        return trimmed.startsWith("v") || trimmed.startsWith("V") ? trimmed.substring(1) : trimmed;
    }

    static final Comparator<String> VERSION_ORDER = (a, b) -> {
        String[] pa = a.split("\\D+");
        String[] pb = b.split("\\D+");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            long x = i < pa.length && !pa[i].isEmpty() ? Long.parseLong(pa[i]) : 0;
            long y = i < pb.length && !pb[i].isEmpty() ? Long.parseLong(pb[i]) : 0;
            if (x != y) {
                return Long.compare(x, y);
            }
        }
        return a.compareTo(b);
    };
}
