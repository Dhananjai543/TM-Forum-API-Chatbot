package com.tmf.chatbot.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a Swagger 2.0 or OpenAPI 3.x document into one chunk per operation and one chunk per schema.
 */
@Component
public class SwaggerChunker {

    private static final Pattern TMF_PATTERN = Pattern.compile("TMF[\\s_-]?(\\d{3})", Pattern.CASE_INSENSITIVE);
    private static final Pattern FILE_VERSION_PATTERN = Pattern.compile("v(\\d+(?:\\.\\d+)*)", Pattern.CASE_INSENSITIVE);
    private static final List<String> HTTP_METHODS = List.of("get", "post", "put", "patch", "delete", "head", "options");
    private static final int MAX_REF_DEPTH = 10;

    private final ObjectMapper jsonMapper = new ObjectMapper();
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
    private final int maxChunkChars;

    @Autowired
    public SwaggerChunker(IngestionProperties properties) {
        this(properties.maxChunkChars());
    }

    SwaggerChunker(int maxChunkChars) {
        if (maxChunkChars < 500) {
            throw new IllegalArgumentException("maxChunkChars must be at least 500");
        }
        this.maxChunkChars = maxChunkChars;
    }

    public ParsedSpec chunk(byte[] content, String source) throws IOException {
        JsonNode root = isYaml(source) ? yamlMapper.readTree(content) : jsonMapper.readTree(content);
        if (root == null || (!root.has("swagger") && !root.has("openapi"))) {
            throw new IllegalArgumentException(source + " is not a Swagger/OpenAPI document");
        }

        JsonNode info = root.path("info");
        String title = info.path("title").asText("").trim();
        String tmf = detectTmf(source, title, info.path("description").asText(""));
        String version = detectVersion(info, source);
        String header = "API: %s %s (version %s)".formatted(tmf, title, version);
        SpecContext ctx = new SpecContext(root, tmf, version, title, source, header);

        List<Document> docs = new ArrayList<>();
        for (Map.Entry<String, JsonNode> path : root.path("paths").properties()) {
            addEndpointChunks(ctx, path.getKey(), path.getValue(), docs);
        }
        for (Map.Entry<String, JsonNode> schema : schemas(root).properties()) {
            addSchemaChunks(ctx, schema.getKey(), schema.getValue(), docs);
        }
        return new ParsedSpec(tmf, version, title, source, List.copyOf(docs));
    }

    private void addEndpointChunks(SpecContext ctx, String path, JsonNode rawPathItem, List<Document> docs) {
        JsonNode pathItem = resolve(ctx.root(), rawPathItem);
        for (String method : HTTP_METHODS) {
            JsonNode op = pathItem.get(method);
            if (op == null || !op.isObject()) {
                continue;
            }
            String name = method.toUpperCase(Locale.ROOT) + " " + path;
            List<String> lines = new ArrayList<>();
            lines.add("Endpoint: " + name);
            addLine(lines, "Operation ID", op.path("operationId").asText(""));
            if (op.path("tags").isArray() && !op.path("tags").isEmpty()) {
                lines.add("Tags: " + joinText(op.path("tags")));
            }
            addLine(lines, "Summary", op.path("summary").asText(""));
            addLine(lines, "Description", op.path("description").asText(""));
            addParameterLines(ctx, mergeParameters(ctx, pathItem.path("parameters"), op.path("parameters")), lines);
            addRequestBodyLine(ctx, op.path("requestBody"), lines);
            addResponseLines(ctx, op.path("responses"), lines);
            addChunks(ctx, ChunkType.ENDPOINT, name, lines, docs);
        }
    }

    private List<JsonNode> mergeParameters(SpecContext ctx, JsonNode pathLevel, JsonNode opLevel) {
        Map<String, JsonNode> byKey = new LinkedHashMap<>();
        for (JsonNode source : List.of(pathLevel, opLevel)) {
            if (!source.isArray()) {
                continue;
            }
            for (JsonNode raw : source) {
                JsonNode param = resolve(ctx.root(), raw);
                byKey.put(param.path("in").asText() + ":" + param.path("name").asText(), param);
            }
        }
        return new ArrayList<>(byKey.values());
    }

    private void addParameterLines(SpecContext ctx, List<JsonNode> params, List<String> lines) {
        List<String> paramLines = new ArrayList<>();
        for (JsonNode param : params) {
            String in = param.path("in").asText("");
            boolean required = param.path("required").asBoolean(false);
            String description = oneLine(param.path("description").asText(""));
            if ("body".equals(in)) {
                lines.add("Request body: " + typeOf(ctx.root(), param.path("schema"))
                        + (required ? " (required)" : " (optional)")
                        + (description.isEmpty() ? "" : " - " + description));
                continue;
            }
            String type = param.has("schema") ? typeOf(ctx.root(), param.get("schema")) : typeOf(ctx.root(), param);
            paramLines.add("- %s (in %s, %s%s)%s".formatted(
                    param.path("name").asText(), in, type, required ? ", required" : "",
                    description.isEmpty() ? "" : ": " + description));
        }
        if (!paramLines.isEmpty()) {
            lines.add("Parameters:");
            lines.addAll(paramLines);
        }
    }

    private void addRequestBodyLine(SpecContext ctx, JsonNode rawBody, List<String> lines) {
        if (rawBody.isMissingNode()) {
            return;
        }
        JsonNode body = resolve(ctx.root(), rawBody);
        String description = oneLine(body.path("description").asText(""));
        lines.add("Request body: " + typeOf(ctx.root(), firstMediaSchema(body.path("content")))
                + (body.path("required").asBoolean(false) ? " (required)" : " (optional)")
                + (description.isEmpty() ? "" : " - " + description));
    }

    private void addResponseLines(SpecContext ctx, JsonNode responses, List<String> lines) {
        if (!responses.isObject() || responses.isEmpty()) {
            return;
        }
        lines.add("Responses:");
        for (Map.Entry<String, JsonNode> entry : responses.properties()) {
            JsonNode response = resolve(ctx.root(), entry.getValue());
            JsonNode schema = response.has("schema") ? response.get("schema") : firstMediaSchema(response.path("content"));
            String description = oneLine(response.path("description").asText(""));
            StringBuilder line = new StringBuilder("- ").append(entry.getKey());
            if (!description.isEmpty()) {
                line.append(' ').append(description);
            }
            if (!schema.isMissingNode()) {
                line.append(": ").append(typeOf(ctx.root(), schema));
            }
            lines.add(line.toString());
        }
    }

    private void addSchemaChunks(SpecContext ctx, String name, JsonNode rawSchema, List<Document> docs) {
        JsonNode schema = resolve(ctx.root(), rawSchema);
        FlatSchema flat = new FlatSchema();
        flatten(ctx.root(), schema, flat, 0);

        List<String> lines = new ArrayList<>();
        lines.add("Schema: " + name);
        addLine(lines, "Description", flat.description);
        if (!flat.parents.isEmpty()) {
            lines.add("Extends: " + String.join(", ", flat.parents));
        }
        if (schema.has("enum")) {
            lines.add("Allowed values: " + joinText(schema.get("enum")));
        }
        if (flat.properties.isEmpty()) {
            if (!schema.has("enum")) {
                lines.add("Type: " + typeOf(ctx.root(), schema));
            }
        } else {
            lines.add("Mandatory (required) fields: "
                    + (flat.required.isEmpty() ? "none" : String.join(", ", flat.required)));
            lines.add("Properties:");
            for (Map.Entry<String, JsonNode> prop : flat.properties.entrySet()) {
                String description = oneLine(prop.getValue().path("description").asText(""));
                lines.add("- %s (%s%s)%s".formatted(
                        prop.getKey(), typeOf(ctx.root(), prop.getValue()),
                        flat.required.contains(prop.getKey()) ? ", required" : "",
                        description.isEmpty() ? "" : ": " + description));
            }
        }
        addChunks(ctx, ChunkType.SCHEMA, name, lines, docs);
    }

    private void flatten(JsonNode root, JsonNode schema, FlatSchema flat, int depth) {
        if (depth > MAX_REF_DEPTH) {
            return;
        }
        if (flat.description.isEmpty()) {
            flat.description = schema.path("description").asText("").trim();
        }
        if (schema.path("required").isArray()) {
            schema.get("required").forEach(r -> flat.required.add(r.asText()));
        }
        for (Map.Entry<String, JsonNode> prop : schema.path("properties").properties()) {
            flat.properties.putIfAbsent(prop.getKey(), prop.getValue());
        }
        if (schema.path("allOf").isArray()) {
            for (JsonNode part : schema.get("allOf")) {
                if (part.has("$ref")) {
                    flat.parents.add(refName(part.get("$ref").asText()));
                } else {
                    flatten(root, part, flat, depth + 1);
                }
            }
        }
    }

    private void addChunks(SpecContext ctx, ChunkType type, String name, List<String> lines, List<Document> docs) {
        String titleLine = lines.get(0);
        int budget = maxChunkChars - ctx.header().length() - titleLine.length() - 32;
        List<String> bodies = pack(lines.subList(1, lines.size()), budget);
        for (int part = 0; part < bodies.size(); part++) {
            String partTitle = bodies.size() > 1
                    ? titleLine + " (part " + (part + 1) + " of " + bodies.size() + ")"
                    : titleLine;
            String text = ctx.header() + "\n" + partTitle + (bodies.get(part).isEmpty() ? "" : "\n" + bodies.get(part));

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put(ChunkMetadata.TMF, ctx.tmf());
            metadata.put(ChunkMetadata.VERSION, ctx.version());
            metadata.put(ChunkMetadata.TYPE, type.value());
            metadata.put(ChunkMetadata.NAME, name);
            metadata.put(ChunkMetadata.SOURCE, ctx.source());
            metadata.put(ChunkMetadata.TITLE, ctx.title());
            metadata.put(ChunkMetadata.PART, part);

            docs.add(Document.builder()
                    .id(ChunkIdFactory.idFor(ctx.tmf(), ctx.version(), type, name, part))
                    .text(text)
                    .metadata(metadata)
                    .build());
        }
    }

    static List<String> pack(List<String> lines, int budget) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : lines) {
            for (String piece : splitLongLine(line, budget)) {
                if (!current.isEmpty() && current.length() + 1 + piece.length() > budget) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
                if (!current.isEmpty()) {
                    current.append('\n');
                }
                current.append(piece);
            }
        }
        if (!current.isEmpty() || parts.isEmpty()) {
            parts.add(current.toString());
        }
        return parts;
    }

    private static List<String> splitLongLine(String line, int budget) {
        if (line.length() <= budget) {
            return List.of(line);
        }
        List<String> pieces = new ArrayList<>();
        for (int start = 0; start < line.length(); start += budget) {
            pieces.add(line.substring(start, Math.min(line.length(), start + budget)));
        }
        return pieces;
    }

    private String typeOf(JsonNode root, JsonNode schema) {
        if (schema == null || schema.isMissingNode() || schema.isNull()) {
            return "unspecified";
        }
        if (schema.has("$ref")) {
            return refName(schema.get("$ref").asText());
        }
        for (String combinator : List.of("allOf", "oneOf", "anyOf")) {
            if (schema.path(combinator).isArray()) {
                List<String> options = new ArrayList<>();
                schema.get(combinator).forEach(s -> options.add(typeOf(root, s)));
                String joined = String.join("allOf".equals(combinator) ? " & " : " | ", options);
                return "allOf".equals(combinator) ? joined : combinator + " [" + joined + "]";
            }
        }
        JsonNode typeNode = schema.path("type");
        String type = typeNode.isArray() ? joinText(typeNode).replace(", ", "|") : typeNode.asText("");
        if ("array".equals(type)) {
            return "array of " + typeOf(root, schema.path("items"));
        }
        StringBuilder sb = new StringBuilder(type.isEmpty() ? "object" : type);
        if (schema.hasNonNull("format")) {
            sb.append(" (").append(schema.get("format").asText()).append(')');
        }
        if (schema.path("enum").isArray()) {
            sb.append(", allowed values: ").append(joinText(schema.get("enum")));
        }
        return sb.toString();
    }

    private static JsonNode schemas(JsonNode root) {
        return root.has("definitions") ? root.path("definitions") : root.path("components").path("schemas");
    }

    private static JsonNode firstMediaSchema(JsonNode content) {
        if (!content.isObject()) {
            return content.path("schema");
        }
        for (Map.Entry<String, JsonNode> media : content.properties()) {
            if (media.getValue().has("schema")) {
                return media.getValue().get("schema");
            }
        }
        return content.path("schema");
    }

    private static JsonNode resolve(JsonNode root, JsonNode node) {
        JsonNode current = node;
        for (int i = 0; i < MAX_REF_DEPTH && current != null && current.has("$ref"); i++) {
            String ref = current.get("$ref").asText();
            if (!ref.startsWith("#/")) {
                return current;
            }
            JsonNode target = root.at(ref.substring(1));
            if (target.isMissingNode()) {
                return current;
            }
            current = target;
        }
        return current;
    }

    private static String refName(String ref) {
        return ref.substring(ref.lastIndexOf('/') + 1);
    }

    static String detectTmf(String source, String title, String description) {
        for (String candidate : List.of(source, title, description)) {
            Matcher matcher = TMF_PATTERN.matcher(candidate == null ? "" : candidate);
            if (matcher.find()) {
                return "TMF" + matcher.group(1);
            }
        }
        throw new IllegalArgumentException("Cannot determine TMF number for " + source
                + "; include it in the file name (e.g. TMF620-ProductCatalog-v4.1.0.swagger.json)");
    }

    static String detectVersion(JsonNode info, String source) {
        String version = info.path("version").asText("").trim();
        if (!version.isEmpty()) {
            return version;
        }
        Matcher matcher = FILE_VERSION_PATTERN.matcher(source);
        if (matcher.find()) {
            return matcher.group(1);
        }
        throw new IllegalArgumentException("Cannot determine API version for " + source);
    }

    private static boolean isYaml(String source) {
        String lower = source.toLowerCase(Locale.ROOT);
        return lower.endsWith(".yaml") || lower.endsWith(".yml");
    }

    private static void addLine(List<String> lines, String label, String value) {
        String trimmed = value == null ? "" : value.trim();
        if (!trimmed.isEmpty()) {
            lines.add(label + ": " + trimmed);
        }
    }

    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    private static String joinText(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(v -> values.add(v.asText()));
        return String.join(", ", values);
    }

    private record SpecContext(JsonNode root, String tmf, String version, String title, String source, String header) {
    }

    private static final class FlatSchema {
        private String description = "";
        private final Set<String> parents = new LinkedHashSet<>();
        private final Set<String> required = new LinkedHashSet<>();
        private final Map<String, JsonNode> properties = new LinkedHashMap<>();
    }
}
