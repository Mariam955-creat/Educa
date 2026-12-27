package com.educa.backend.translation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface MachineTranslationRepository extends JpaRepository<MachineTranslation, Long> {

    List<MachineTranslation> findByEntityTypeAndLangAndEntityIdIn(String entityType, String lang, Collection<Long> ids);

    Optional<MachineTranslation> findByEntityTypeAndEntityIdAndFieldAndLang(String entityType, Long entityId,
            String field, String lang);
}
