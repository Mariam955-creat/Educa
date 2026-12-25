package com.educa.backend.course;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.course.dto.GradeLevelDto;
import com.educa.backend.course.dto.GradeLevelRequest;
import com.educa.backend.course.dto.UpdateGradeLevelRequest;

/** Niveaux scolaires : lecture publique des niveaux actifs, gestion par l'administration. */
@Service
public class GradeLevelService {

    private final GradeLevelRepository repository;

    public GradeLevelService(GradeLevelRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<GradeLevelDto> listActive() {
        return repository.findAllByActiveTrueOrderByPositionAscIdAsc().stream().map(GradeLevelService::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<GradeLevelDto> listAll() {
        return repository.findAllByOrderByPositionAscIdAsc().stream().map(GradeLevelService::toDto).toList();
    }

    /** Niveaux demandés, dans l'ordre d'affichage ; ({@code 400}) si l'un est inconnu ou désactivé. */
    @Transactional(readOnly = true)
    public List<GradeLevelDto> requireActive(Collection<Long> ids) {
        List<GradeLevel> levels = repository.findAllById(ids);
        if (levels.size() != ids.size() || levels.stream().anyMatch(level -> !level.isActive())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Niveau scolaire inconnu ou désactivé");
        }
        return levels.stream()
                .sorted((a, b) -> a.getPosition() != b.getPosition()
                        ? Integer.compare(a.getPosition(), b.getPosition()) : a.getId().compareTo(b.getId()))
                .map(GradeLevelService::toDto).toList();
    }

    /** Niveaux par id, dans l'ordre d'affichage (actifs ou non : un cours garde un niveau désactivé depuis). */
    @Transactional(readOnly = true)
    public List<GradeLevelDto> byIds(Collection<Long> ids) {
        return repository.findAllById(ids).stream()
                .sorted((a, b) -> a.getPosition() != b.getPosition()
                        ? Integer.compare(a.getPosition(), b.getPosition()) : a.getId().compareTo(b.getId()))
                .map(GradeLevelService::toDto).toList();
    }

    @Transactional
    public GradeLevelDto create(GradeLevelRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Ce code de niveau existe déjà");
        }
        GradeLevel level = new GradeLevel();
        level.setCode(code);
        level.setName(request.name().trim());
        level.setPosition(request.position() != null ? request.position() : nextPosition());
        return toDto(repository.save(level));
    }

    @Transactional
    public GradeLevelDto update(Long id, UpdateGradeLevelRequest request) {
        GradeLevel level = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Niveau scolaire introuvable"));
        if (request.name() != null) {
            if (request.name().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Le nom du niveau est obligatoire");
            }
            level.setName(request.name().trim());
        }
        if (request.position() != null) {
            level.setPosition(request.position());
        }
        if (request.active() != null) {
            level.setActive(request.active());
        }
        return toDto(repository.save(level));
    }

    private int nextPosition() {
        return repository.findAllByOrderByPositionAscIdAsc().stream()
                .mapToInt(GradeLevel::getPosition).max().orElse(0) + 10;
    }

    static GradeLevelDto toDto(GradeLevel level) {
        return new GradeLevelDto(level.getId(), level.getCode(), level.getName(), level.getPosition(), level.isActive());
    }
}
