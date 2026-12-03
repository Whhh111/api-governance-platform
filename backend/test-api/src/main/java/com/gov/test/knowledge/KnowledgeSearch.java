package com.gov.test.knowledge;

import com.gov.test.mapper.governance.KnowledgeReadMapper;
import com.gov.test.mapper.governance.KnowledgeReadMapper.Article;
import com.gov.test.mapper.governance.KnowledgeReadMapper.ArticleHeader;
import com.gov.test.knowledge.QdrantKnowledgeIndex.Candidate;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Service
public class KnowledgeSearch {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeSearch.class);
    private static final int CHUNK_SIZE = 560;
    private static final int OVERLAP = 72;
    private static final int HIT_LIMIT = 4;

    private final KnowledgeReadMapper articles;
    private final KnowledgeEmbeddings embeddings;
    private final QdrantKnowledgeIndex vectors;
    private final boolean enabled;
    private final String version;
    private final ExecutorService indexer = Executors.newSingleThreadExecutor(task -> new Thread(task, "knowledge-index"));
    private final AtomicBoolean indexing = new AtomicBoolean();

    KnowledgeSearch(KnowledgeReadMapper articles, KnowledgeEmbeddings embeddings, QdrantKnowledgeIndex vectors,
                    @Value("${app.rag.enabled}") boolean enabled) {
        this.articles = articles;
        this.embeddings = embeddings;
        this.vectors = vectors;
        this.enabled = enabled;
        this.version = vectors.version(embeddings.version());
    }

    public boolean enabled() {
        return enabled;
    }

    public List<Hit> search(String query) {
        String question = query.strip();
        if (!enabled || question.isBlank() || question.length() > 500) return List.of();
        var hits = new LinkedHashMap<Long, Hit>();
        try {
            if (embeddings.configured() && vectors.isReady()) {
                searchVectors(question).forEach(hit -> hits.put(hit.id(), hit));
            }
        } catch (DataAccessException | RestClientException ex) {
            log.debug("Knowledge vector search unavailable: {}", ex.getClass().getSimpleName());
        }
        if (hits.size() < HIT_LIMIT) {
            try {
                Set<Long> tokens = bigrams(question);
                for (Article article : articles.searchKeywords(question)) {
                    if (!hits.containsKey(article.id())) {
                        hits.put(article.id(), new Hit(article.id(), article.title(),
                                bestExcerpt(article.content(), tokens), "keyword"));
                    }
                    if (hits.size() == HIT_LIMIT) break;
                }
            } catch (DataAccessException ex) {
                log.debug("Knowledge text search unavailable: {}", ex.getClass().getSimpleName());
            }
        }
        return List.copyOf(hits.values());
    }

    @Scheduled(initialDelay = 1500, fixedDelayString = "${app.rag.index-interval}")
    void queueIndex() {
        if (enabled && embeddings.configured() && indexing.compareAndSet(false, true)) {
            indexer.execute(() -> {
                try {
                    if (vectors.ensureCollection()) articles.resetIndex(version);
                    for (ArticleHeader article : articles.retired(version)) {
                        vectors.deleteThrough(article.id(), article.revision());
                        articles.markRetired(article.id(), article.revision(), version);
                    }
                    for (Article article : articles.pending(version)) {
                        buildIndex(article);
                    }
                } catch (DataAccessException | RestClientException ex) {
                    log.debug("Knowledge indexing will retry: {}", ex.getClass().getSimpleName());
                } finally {
                    indexing.set(false);
                }
            });
        }
    }

    @PreDestroy
    void stopIndexing() {
        indexer.shutdownNow();
    }

    private void buildIndex(Article article) {
        List<String> segments = split(article.content());
        List<String> input = segments.stream().map(text -> article.title() + "\n" + text).toList();
        vectors.upsert(article.id(), article.revision(), version, segments, embeddings.embed(input));
        if (articles.saveIndex(article.id(), article.revision(), version) == 1 && article.revision() > 1) {
            vectors.deleteThrough(article.id(), article.revision() - 1);
        }
    }

    private List<Hit> searchVectors(String question) {
        float[] query = embeddings.embed(List.of(question)).get(0);
        List<Candidate> ranked = vectors.search(query, version);
        if (ranked.isEmpty()) return List.of();
        var active = articles.activeHeaders(ranked.stream().map(Candidate::id).distinct().toList(), version).stream()
                .collect(Collectors.toMap(ArticleHeader::id, header -> header));
        var hits = new LinkedHashMap<Long, Hit>();
        for (Candidate candidate : ranked) {
            ArticleHeader header = active.get(candidate.id());
            if (header != null && header.revision() == candidate.revision()) {
                hits.putIfAbsent(candidate.id(), new Hit(candidate.id(), header.title(), candidate.text(), "vector"));
                if (hits.size() == HIT_LIMIT) break;
            }
        }
        return List.copyOf(hits.values());
    }

    private static List<String> split(String content) {
        int[] points = content.codePoints().toArray();
        var segments = new ArrayList<String>();
        for (int start = 0; start < points.length; ) {
            int end = Math.min(start + CHUNK_SIZE, points.length);
            if (end < points.length) {
                int boundary = end - 1;
                while (boundary >= start + CHUNK_SIZE / 2 && !isBoundary(points[boundary])) boundary--;
                if (boundary >= start + CHUNK_SIZE / 2) end = boundary + 1;
            }
            String segment = new String(points, start, end - start).strip();
            if (!segment.isEmpty()) segments.add(segment);
            if (end == points.length) break;
            start = end - OVERLAP;
        }
        return segments;
    }

    private static boolean isBoundary(int point) {
        return point == '\n' || point == '。' || point == '！' || point == '？' || point == '.' || point == '?';
    }

    private static Set<Long> bigrams(String text) {
        int[] points = text.toLowerCase(Locale.ROOT).codePoints().toArray();
        var terms = new HashSet<Long>();
        for (int i = 1; i < points.length; i++) {
            if (Character.isLetterOrDigit(points[i - 1]) && Character.isLetterOrDigit(points[i])) {
                terms.add(((long) points[i - 1] << 21) | points[i]);
            }
        }
        return terms;
    }

    private static String bestExcerpt(String content, Set<Long> terms) {
        return split(content).stream()
                .max(Comparator.comparingLong(segment -> bigrams(segment).stream().filter(terms::contains).count()))
                .orElse("");
    }

    public record Hit(long id, String title, String excerpt, String method) {}
}
