package com.educa.backend.translation;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Client de l'API DeepL (v2). Une clé de l'offre gratuite (suffixe {@code :fx}) vise {@code api-free.deepl.com},
 * une clé Pro {@code api.deepl.com}. Les textes sont envoyés par lots ; l'anglais cible est l'anglais britannique.
 */
class DeepLTranslator implements MachineTranslator {

    private static final Logger log = LoggerFactory.getLogger(DeepLTranslator.class);
    /** DeepL accepte 50 textes par requête ; on reste en dessous et on borne la taille d'un lot. */
    private static final int MAX_TEXTS = 40;
    private static final int MAX_CHARS = 60_000;

    private final String apiKey;
    private final String baseUrl;
    private final HttpClient http;
    private final ObjectMapper json;

    DeepLTranslator(String apiKey, ObjectMapper json) {
        this.apiKey = apiKey;
        this.baseUrl = apiKey.endsWith(":fx") ? "https://api-free.deepl.com" : "https://api.deepl.com";
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.json = json;
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public List<String> translate(List<String> texts, String sourceLang, String targetLang) {
        List<String> out = new ArrayList<>(texts.size());
        List<String> batch = new ArrayList<>();
        int chars = 0;
        for (String text : texts) {
            if (!batch.isEmpty() && (batch.size() >= MAX_TEXTS || chars + text.length() > MAX_CHARS)) {
                out.addAll(call(batch, sourceLang, targetLang));
                batch = new ArrayList<>();
                chars = 0;
            }
            batch.add(text);
            chars += text.length();
        }
        if (!batch.isEmpty()) {
            out.addAll(call(batch, sourceLang, targetLang));
        }
        return out;
    }

    private List<String> call(List<String> texts, String sourceLang, String targetLang) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", texts);
        if (sourceLang != null) {
            // Sans langue d'origine (avis, profils, témoignages), DeepL la détecte
            body.put("source_lang", sourceLang.toUpperCase(Locale.ROOT));
        }
        body.put("target_lang", target(targetLang));
        body.put("preserve_formatting", true);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v2/translate"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", "DeepL-Auth-Key " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            // 429 / 503 : DeepL demande de ralentir — nouvel essai après 1 s, 2 s puis 4 s
            for (long wait = 1000; (response.statusCode() == 429 || response.statusCode() == 503) && wait <= 4000;
                    wait *= 2) {
                Thread.sleep(wait);
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
            }
            if (response.statusCode() != 200) {
                // 456 : quota du mois épuisé ; 429 : trop de requêtes ; 403 : clé refusée
                throw new IllegalStateException("DeepL a répondu " + response.statusCode());
            }
            List<String> translated = new ArrayList<>(texts.size());
            for (JsonNode node : json.readTree(response.body()).get("translations")) {
                translated.add(node.get("text").asString());
            }
            if (translated.size() != texts.size()) {
                throw new IllegalStateException("Réponse DeepL incomplète");
            }
            return translated;
        } catch (IOException e) {
            throw new IllegalStateException("DeepL injoignable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Traduction interrompue", e);
        }
    }

    @Override
    public Optional<Usage> usage() {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v2/usage"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "DeepL-Auth-Key " + apiKey)
                    .GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            JsonNode node = json.readTree(response.body());
            return Optional.of(new Usage(node.get("character_count").asLong(), node.get("character_limit").asLong()));
        } catch (IOException | RuntimeException e) {
            log.warn("Consommation DeepL indisponible : {}", e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /** Codes cibles DeepL : l'anglais doit être précisé (britannique ici). */
    private static String target(String lang) {
        String code = lang.toUpperCase(Locale.ROOT);
        return code.equals("EN") ? "EN-GB" : code;
    }
}
