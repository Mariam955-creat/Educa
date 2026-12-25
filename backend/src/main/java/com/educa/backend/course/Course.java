package com.educa.backend.course;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "courses")
@Getter
@Setter
@NoArgsConstructor
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id du formateur propriétaire (module {@code user}). Pas de relation JPA : couplage par id. */
    @Column(name = "instructor_id", nullable = false)
    private Long instructorId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, unique = true, length = 220)
    private String slug;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false, length = 2)
    private String language = "fr";

    @Column(nullable = false)
    private boolean published = false;

    /** Validation par l'administration avant la première publication. */
    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 10)
    private CourseReviewStatus reviewStatus = CourseReviewStatus.DRAFT;

    /** Motif du dernier refus (affiché au formateur), {@code null} sinon. */
    @Column(name = "review_reason", columnDefinition = "text")
    private String reviewReason;

    @Column(name = "submitted_at")
    private java.time.Instant submittedAt;

    @Column(name = "reviewed_at")
    private java.time.Instant reviewedAt;

    @Column(name = "control_weight", nullable = false)
    private int controlWeight = 40;

    @Column(name = "exam_weight", nullable = false)
    private int examWeight = 60;

    @Column(name = "pass_threshold", nullable = false)
    private int passThreshold = 70;

    /** Prix d'achat unique du cours, fixé par le formateur. {@code 0} = cours gratuit. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    // ---------- page de présentation ----------

    /** Accroche affichée sous le titre. */
    @Column(length = 200)
    private String subtitle;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CourseCategory category;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CourseLevel level;

    /** Durée estimée pour suivre le cours, en heures. */
    @Column(name = "duration_hours", precision = 5, scale = 1)
    private BigDecimal durationHours;

    /** « Ce que vous apprendrez » : une entrée par ligne. */
    @Column(columnDefinition = "text")
    private String objectives;

    /** Prérequis : une entrée par ligne. */
    @Column(columnDefinition = "text")
    private String prerequisites;

    @Column(name = "target_audience", columnDefinition = "text")
    private String targetAudience;

    /** Clé de stockage de l'image de couverture (module {@code storage}), {@code null} si aucune. */
    @Column(name = "cover_image_key", length = 500)
    private String coverImageKey;

    /** Type MIME détecté de l'image de couverture. */
    @Column(name = "cover_image_type", length = 100)
    private String coverImageType;

    /** Prix promotionnel (strictement inférieur à {@code price}), {@code null} = pas de promotion. */
    @Column(name = "promo_price", precision = 10, scale = 2)
    private BigDecimal promoPrice;

    /** Fin de la promotion ; {@code null} = sans date de fin. */
    @Column(name = "promo_ends_at")
    private Instant promoEndsAt;

    /** Clé de stockage de la vidéo de démo (environ une minute), {@code null} si aucune. */
    @Column(name = "preview_video_key", length = 500)
    private String previewVideoKey;

    /** Type MIME détecté de la vidéo de démo. */
    @Column(name = "preview_video_type", length = 100)
    private String previewVideoType;

    /** Date de mise à la corbeille ; {@code null} = cours actif. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Promotion en cours à l'instant {@code now} (définie, moins chère, pas encore terminée). */
    /** Proposé aux élèves de ce niveau : publié, ouvert aux écoles et confirmé par l'administration. */
    public boolean isOpenToSchoolLevel(Long gradeLevelId) {
        return published && deletedAt == null && schoolEligible && schoolAccessConfirmed
                && gradeLevelId != null && gradeLevelIds.contains(gradeLevelId);
    }

    public boolean isPromoActive(Instant now) {
        return promoPrice != null && promoPrice.compareTo(price) < 0
                && (promoEndsAt == null || now.isBefore(promoEndsAt));
    }

    /** Prix réellement payé à l'instant {@code now} : le prix promotionnel s'il est actif, sinon le prix normal. */
    public BigDecimal effectivePrice(Instant now) {
        return isPromoActive(now) ? promoPrice : price;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Le formateur ouvre le cours aux licences école (avec les niveaux scolaires proposés ci-dessous). */
    @Column(name = "school_eligible", nullable = false)
    private boolean schoolEligible;

    /** L'administration a confirmé l'ouverture aux écoles et les niveaux ; remis à faux si le formateur les change. */
    @Column(name = "school_access_confirmed", nullable = false)
    private boolean schoolAccessConfirmed;

    /** Niveaux scolaires (module {@code course}, table {@code grade_levels}) auxquels le cours est destiné. */
    @ElementCollection
    @CollectionTable(name = "course_grade_levels", joinColumns = @JoinColumn(name = "course_id"))
    @Column(name = "grade_level_id")
    private Set<Long> gradeLevelIds = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<Chapter> chapters = new ArrayList<>();

    public void addChapter(Chapter chapter) {
        chapter.setCourse(this);
        this.chapters.add(chapter);
    }
}
