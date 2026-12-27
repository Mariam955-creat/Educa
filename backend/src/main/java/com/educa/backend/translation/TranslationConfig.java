package com.educa.backend.translation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.ObjectMapper;

/** Choisit DeepL si une clé est configurée ({@code DEEPL_API_KEY}), sinon le repli sans traduction. */
@Configuration(proxyBeanMethods = false)
class TranslationConfig {

    private static final Logger log = LoggerFactory.getLogger(TranslationConfig.class);

    @Bean
    MachineTranslator machineTranslator(@Value("${educa.translation.deepl.api-key:}") String apiKey,
            ObjectMapper json) {
        if (apiKey == null || apiKey.isBlank()) {
            log.info("Traduction automatique désactivée (DEEPL_API_KEY absente)");
            return new DisabledTranslator();
        }
        log.info("Traduction automatique des contenus : DeepL");
        return new DeepLTranslator(apiKey.trim(), json);
    }
}
