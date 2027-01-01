package com.tmf.chatbot.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternUtils;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);
    private static final int ADD_BATCH_SIZE = 25;

    private final VectorStore vectorStore;
    private final SwaggerChunker chunker;
    private final IngestionManifestRepository manifest;
    private final IngestionProperties properties;
    private final ResourcePatternResolver resolver;

    public IngestionService(VectorStore vectorStore, SwaggerChunker chunker, IngestionManifestRepository manifest,
                            IngestionProperties properties, ResourceLoader resourceLoader) {
        this.vectorStore = vectorStore;
        this.chunker = chunker;
        this.manifest = manifest;
        this.properties = properties;
        this.resolver = ResourcePatternUtils.getResourcePatternResolver(resourceLoader);
    }

    public synchronized List<IngestionResult> ingestAll(boolean force) {
        List<Resource> specs = findSpecs();
        if (specs.isEmpty()) {
            log.warn("No spec files found in {}", properties.locations());
            return List.of();
        }
        Map<String, String> seen = new HashMap<>();
        List<HashedSpec> parsed = new ArrayList<>();
        for (Resource resource : specs) {
            HashedSpec spec = parse(resource);
            String key = spec.parsed().tmf() + " " + spec.parsed().version();
            String previous = seen.putIfAbsent(key, spec.parsed().source());
            if (previous != null) {
                throw new IllegalStateException("Both " + previous + " and " + spec.parsed().source()
                        + " contain " + key + "; keep only one file per TMF API version");
            }
            parsed.add(spec);
        }
        return parsed.stream().map(spec -> ingest(spec, force)).toList();
    }

    private IngestionResult ingest(HashedSpec spec, boolean force) {
        ParsedSpec p = spec.parsed();
        String sha = spec.sha256();
        boolean unchanged = manifest.findSha(p.tmf(), p.version()).filter(sha::equals).isPresent();
        if (unchanged && !force) {
            log.info("Skipping {} ({} {}): unchanged since last ingestion", p.source(), p.tmf(), p.version());
            return result(p, IngestionResult.Status.SKIPPED_UNCHANGED);
        }

        log.info("Ingesting {} ({} {}): {} chunks", p.source(), p.tmf(), p.version(), p.chunks().size());
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        vectorStore.delete(b.and(b.eq(ChunkMetadata.TMF, p.tmf()), b.eq(ChunkMetadata.VERSION, p.version())).build());

        for (int from = 0; from < p.chunks().size(); from += ADD_BATCH_SIZE) {
            int to = Math.min(p.chunks().size(), from + ADD_BATCH_SIZE);
            vectorStore.add(p.chunks().subList(from, to));
            log.info("  embedded {}/{} chunks", to, p.chunks().size());
        }

        long stored = manifest.countChunks(p.tmf(), p.version());
        if (stored != p.chunks().size()) {
            throw new IllegalStateException("Expected %d chunks for %s %s but found %d; re-run ingestion"
                    .formatted(p.chunks().size(), p.tmf(), p.version(), stored));
        }
        manifest.upsert(p.tmf(), p.version(), p.source(), sha, p.chunks().size());
        return result(p, IngestionResult.Status.INGESTED);
    }

    private List<Resource> findSpecs() {
        Map<String, Resource> unique = new LinkedHashMap<>();
        for (String location : properties.locations()) {
            try {
                for (Resource resource : resolver.getResources(location)) {
                    if (resource.exists() && resource.isReadable()) {
                        unique.putIfAbsent(resource.getURI().toString(), resource);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot resolve spec location " + location, e);
            }
        }
        return unique.values().stream()
                .sorted(Comparator.comparing(r -> String.valueOf(r.getFilename())))
                .toList();
    }

    private HashedSpec parse(Resource resource) {
        String source = resource.getFilename();
        try (InputStream in = resource.getInputStream()) {
            byte[] content = in.readAllBytes();
            return new HashedSpec(chunker.chunk(content, source), sha256(content));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read spec " + source, e);
        }
    }

    private static IngestionResult result(ParsedSpec spec, IngestionResult.Status status) {
        return new IngestionResult(spec.source(), spec.tmf(), spec.version(), status, spec.chunks().size());
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record HashedSpec(ParsedSpec parsed, String sha256) {
    }
}
