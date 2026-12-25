package com.educa.backend.course;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.course.dto.CourseSchoolAccessDto;
import com.educa.backend.security.CurrentUser;
import com.educa.backend.user.UserService;

/**
 * Ouverture des cours aux licences école : le formateur coche « éligible » et propose des niveaux scolaires ;
 * l'administration confirme (ou corrige) en validant le cours, ou plus tard pour un cours déjà validé. Seuls les
 * cours éligibles et confirmés sont proposés aux élèves des écoles.
 */
@Service
public class CourseSchoolAccessService {

    private final CourseRepository courseRepository;
    private final CourseService courseService;
    private final GradeLevelService gradeLevelService;
    private final UserService userService;

    public CourseSchoolAccessService(CourseRepository courseRepository, CourseService courseService,
            GradeLevelService gradeLevelService, UserService userService) {
        this.courseRepository = courseRepository;
        this.courseService = courseService;
        this.gradeLevelService = gradeLevelService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public CourseSchoolAccessDto get(Long courseId) {
        return toDto(courseService.requireOwned(courseId));
    }

    /**
     * Le formateur (ou l'admin) fixe l'ouverture aux écoles. Une modification par le formateur repasse en attente
     * de confirmation ; l'admin, lui, confirme directement. Sans changement réel, la confirmation est conservée.
     */
    @Transactional
    public CourseSchoolAccessDto update(Long courseId, boolean eligible, List<Long> gradeLevelIds) {
        Course course = courseService.requireOwned(courseId);
        Set<Long> levels = eligible ? validated(course, gradeLevelIds) : Set.of();
        boolean changed = course.isSchoolEligible() != eligible || !course.getGradeLevelIds().equals(levels);
        course.setSchoolEligible(eligible);
        course.getGradeLevelIds().clear();
        course.getGradeLevelIds().addAll(levels);
        if (CurrentUser.isAdmin()) {
            course.setSchoolAccessConfirmed(eligible);
        } else if (changed) {
            course.setSchoolAccessConfirmed(false);
        }
        return toDto(course);
    }

    /** Confirmation par l'admin d'un cours éligible, avec correction éventuelle des niveaux. */
    @Transactional
    public CourseSchoolAccessDto confirm(Long courseId, List<Long> gradeLevelIds) {
        Course course = courseService.requireCourse(courseId);
        if (!course.isSchoolEligible()) {
            throw new ConflictException("Ce cours n'est pas ouvert aux écoles");
        }
        applyConfirmation(course, gradeLevelIds);
        return toDto(course);
    }

    /**
     * Appelé à la validation d'un cours : s'il est ouvert aux écoles, ses niveaux (éventuellement corrigés par
     * l'admin) sont confirmés en même temps.
     */
    @Transactional
    public void confirmOnApproval(Course course, List<Long> gradeLevelIds) {
        if (course.isSchoolEligible()) {
            applyConfirmation(course, gradeLevelIds);
        }
    }

    /** Cours déjà validés dont l'ouverture aux écoles attend la confirmation de l'admin. */
    @Transactional(readOnly = true)
    public Page<CourseSchoolAccessDto> pending(Pageable pageable) {
        return courseRepository.findBySchoolEligibleTrueAndSchoolAccessConfirmedFalseAndReviewStatusAndDeletedAtIsNull(
                CourseReviewStatus.APPROVED, pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public long countPending() {
        return courseRepository.countBySchoolEligibleTrueAndSchoolAccessConfirmedFalseAndReviewStatusAndDeletedAtIsNull(
                CourseReviewStatus.APPROVED);
    }

    private void applyConfirmation(Course course, List<Long> gradeLevelIds) {
        if (gradeLevelIds != null) {
            Set<Long> levels = validated(course, gradeLevelIds);
            course.getGradeLevelIds().clear();
            course.getGradeLevelIds().addAll(levels);
        } else if (course.getGradeLevelIds().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choisissez au moins un niveau scolaire");
        }
        course.setSchoolAccessConfirmed(true);
    }

    /**
     * Au moins un niveau ; les nouveaux niveaux doivent être actifs (un niveau désactivé depuis, déjà rattaché au
     * cours, peut être conservé).
     */
    private Set<Long> validated(Course course, Collection<Long> ids) {
        Set<Long> levels = new HashSet<>(ids);
        if (levels.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choisissez au moins un niveau scolaire");
        }
        Set<Long> added = new HashSet<>(levels);
        added.removeAll(course.getGradeLevelIds());
        if (!added.isEmpty()) {
            gradeLevelService.requireActive(added);
        }
        return levels;
    }

    private CourseSchoolAccessDto toDto(Course course) {
        return new CourseSchoolAccessDto(course.getId(), course.getSlug(), course.getTitle(),
                userService.displayNameById(course.getInstructorId()), course.isSchoolEligible(),
                course.isSchoolAccessConfirmed(), gradeLevelService.byIds(course.getGradeLevelIds()));
    }
}
