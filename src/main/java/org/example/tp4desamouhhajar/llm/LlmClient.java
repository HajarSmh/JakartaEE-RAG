package org.example.tp4desamouhhajar.llm;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.rag.DefaultRetrievalAugmentor;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.query.router.LanguageModelQueryRouter;
import dev.langchain4j.rag.query.router.QueryRouter;
import dev.langchain4j.rag.query.transformer.CompressingQueryTransformer;
import dev.langchain4j.rag.query.transformer.QueryTransformer;
import dev.langchain4j.service.AiServices;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;

import java.io.Serializable;
import java.time.Duration;

/**
 * Classe "métier" liée au LLM (Gemini), qui s'appuie sur LangChain4j.
 * De portée dependent : une instance par backing bean (donc par conversation), avec sa propre mémoire.
 * Fonctionnalités de RAG utilisées :
 * - transformation de la question (CompressingQueryTransformer),
 * - routage entre 2 sources PDF (LanguageModelQueryRouter).
 */
@Dependent
public class LlmClient implements Serializable {

    @Inject
    private RagService ragService;

    /** Le rôle que l'utilisateur choisit pour l'assistant IA. */
    private String systemRole;

    private Assistant assistant;
    private ChatMemory chatMemory;

    @PostConstruct
    void init() {
        // Clé secrète de l'API, lue dans la variable d'environnement
        String apiKey = System.getenv("GEMINI_KEY");

        ChatModel model = GoogleAiGeminiChatModel.builder()
                .apiKey(apiKey)
                .modelName("gemini-3.5-flash-lite")
                .timeout(Duration.ofSeconds(180))
                .maxRetries(3)
                .logRequestsAndResponses(true)
                .build();

        this.chatMemory = MessageWindowChatMemory.withMaxMessages(20);

        // Fonctionnalité 1 : le LLM reformule la question en une question autonome,
        // en tenant compte de l'historique de la conversation
        QueryTransformer queryTransformer = new CompressingQueryTransformer(model);

        // Fonctionnalité 2 : le LLM choisit la source (cours ou cuisine) la mieux adaptée à la question
        QueryRouter queryRouter = new LanguageModelQueryRouter(model, ragService.getSources());

        RetrievalAugmentor retrievalAugmentor = DefaultRetrievalAugmentor.builder()
                .queryTransformer(queryTransformer)
                .queryRouter(queryRouter)
                .build();

        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .chatMemory(chatMemory)
                .retrievalAugmentor(retrievalAugmentor)
                .build();
    }

    /**
     * Définit le rôle système. Le contexte change complètement : la mémoire est vidée,
     * puis le rôle est ajouté à la mémoire comme SystemMessage pour que le LLM en tienne compte.
     *
     * @param systemRole le rôle système choisi dans la liste déroulante.
     */
    public void setSystemRole(String systemRole) {
        this.systemRole = systemRole;
        this.chatMemory.clear();
        this.chatMemory.add(SystemMessage.from(systemRole));
    }

    /**
     * Envoie une question au LLM (avec RAG) et retourne sa réponse.
     *
     * @param prompt la question de l'utilisateur.
     * @return la réponse du LLM.
     */
    public String envoyerRequete(String prompt) {
        return this.assistant.chat(prompt);
    }
}