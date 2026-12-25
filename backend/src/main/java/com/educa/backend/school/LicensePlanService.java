package com.educa.backend.school;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.school.dto.LicensePlanDto;
import com.educa.backend.school.dto.UpdateLicensePlanRequest;

/** Formules des licences école : liste publique (formules actives) et modification par l'administration. */
@Service
public class LicensePlanService {

    private final LicensePlanRepository repository;

    public LicensePlanService(LicensePlanRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<LicensePlanDto> listActive() {
        return repository.findAllByActiveTrueOrderByPositionAsc().stream().map(LicensePlanService::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<LicensePlanDto> listAll() {
        return repository.findAllByOrderByPositionAsc().stream().map(LicensePlanService::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<LicensePlan> listActiveEntities() {
        return repository.findAllByActiveTrueOrderByPositionAsc();
    }

    @Transactional(readOnly = true)
    public java.util.Optional<LicensePlan> find(String code) {
        return code == null ? java.util.Optional.empty() : repository.findByCodeIgnoreCase(code);
    }

    @Transactional(readOnly = true)
    public LicensePlan require(String code) {
        return repository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new ResourceNotFoundException("Formule inconnue : " + code));
    }

    @Transactional
    public LicensePlanDto update(String code, UpdateLicensePlanRequest request) {
        LicensePlan plan = require(code);
        if (request.seats() != null) {
            plan.setSeats(request.seats());
        }
        if (request.durationDays() != null) {
            plan.setDurationDays(request.durationDays());
        }
        if (request.price() != null) {
            plan.setPrice(request.price());
        }
        if (request.active() != null) {
            plan.setActive(request.active());
        }
        return toDto(repository.save(plan));
    }

    static LicensePlanDto toDto(LicensePlan plan) {
        return new LicensePlanDto(plan.getId(), plan.getCode(), plan.getSeats(), plan.getDurationDays(), plan.getPrice(),
                plan.isTrial(), plan.isActive(), plan.getPosition());
    }
}
