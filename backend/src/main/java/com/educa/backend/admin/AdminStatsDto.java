package com.educa.backend.admin;

import java.math.BigDecimal;

/** Indicateurs du tableau de bord admin ; « recent » = 30 derniers jours. */
public record AdminStatsDto(Users users, Courses courses, Enrollments enrollments, Revenue revenue,
                            Subscriptions subscriptions, long certificates, Reviews reviews,
                            long pendingTestimonials) {

    /** {@code instructorRequests} : demandes de rôle formateur en attente. */
    public record Users(long total, long learners, long instructors, long admins, long disabled, long recent,
            long instructorRequests) {
    }

    public record Courses(long total, long published, long drafts) {
    }

    public record Enrollments(long total, long recent) {
    }

    public record Revenue(BigDecimal total, long sales, BigDecimal recent, long recentSales, String currency) {
    }

    /** @param revenue montant total des pass d'abonnement (déjà compris dans {@link Revenue#total}) */
    public record Subscriptions(long active, BigDecimal revenue) {
    }

    /** @param average note moyenne sur 5, {@code null} sans avis */
    public record Reviews(long count, Double average) {
    }
}
