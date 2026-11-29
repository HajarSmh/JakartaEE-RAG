package org.example.tp4desamouhhajar.llm;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.bgesmallenv15q.BgeSmallEnV15QuantizedEmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Phase 1 du RAG (ingestion des 2 documents PDF), faite une seule fois pour toute l'application.
 * Les embeddings sont gardés dans 2 magasins en mémoire, un par document.
 * Les instances de LlmClient (une par conversation) partagent les ContentRetrievers créés ici.
 */
@ApplicationScoped
public class RagService {

    // Les 2 fichiers PDF, placés dans src/main/resources
    private static final String FICHIER_COURS = "rag.pdf";
    private static final String FICHIER_CUISINE = "30-recettes-preferees-des-francais.pdf";

    private ContentRetriever retrieverCours;
    private ContentRetriever retrieverCuisine;

    // Description de chaque source, en langage naturel (lue par le LLM qui fait le routage)
    private final Map<ContentRetriever, String> sources = new LinkedHashMap<>();

    @PostConstruct
    void init() {
        EmbeddingModel embeddingModel = new BgeSmallEnV15QuantizedEmbeddingModel();

        retrieverCours = creerContentRetriever(ingerer(FICHIER_COURS, embeddingModel), embeddingModel);
        retrieverCuisine = creerContentRetriever(ingerer(FICHIER_CUISINE, embeddingModel), embeddingModel);

        sources.put(retrieverCours,
                "Support de cours sur le fine-tuning et le RAG (Retrieval Augmented Generation) "
                        + "avec les modèles de langage (LLM) : intelligence artificielle, embeddings, LangChain4j");
        sources.put(retrieverCuisine,
                "Livre de cuisine : les 30 recettes préférées des Français "
                        + "(ingrédients, préparation, temps de cuisson, plats)");
    }

    /**
     * Charge un PDF du classpath, le découpe, calcule les embeddings et les enregistre dans un magasin.
     */
    private EmbeddingStore<TextSegment> ingerer(String fichier, EmbeddingModel embeddingModel) {
        // Le classloader du contexte retrouve les fichiers de WEB-INF/classes dans le WAR
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(fichier)) {
            if (in == null) {
                throw new IllegalStateException("Fichier introuvable dans le classpath : " + fichier);
            }
            Document document = new ApacheTikaDocumentParser().parse(in);
            DocumentSplitter splitter = DocumentSplitters.recursive(300, 30);
            List<TextSegment> segments = splitter.split(document);
            List<Embedding> embeddings = embeddingModel.embedAll(segments).content();
            EmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();
            store.addAll(embeddings, segments);
            return store;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ContentRetriever creerContentRetriever(EmbeddingStore<TextSegment> store, EmbeddingModel embeddingModel) {
        return EmbeddingStoreContentRetriever.builder()
                .embeddingStore(store)
                .embeddingModel(embeddingModel)
                .maxResults(2)
                .minScore(0.5)
                .build();
    }

    /**
     * @return les ContentRetrievers avec la description de leur source, pour le routage.
     */
    public Map<ContentRetriever, String> getSources() {
        return sources;
    }
}