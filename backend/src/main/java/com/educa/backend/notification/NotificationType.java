package com.educa.backend.notification;

/** Type d'une notification : l'interface en tire le texte traduit (le serveur ne stocke pas de phrase). */
public enum NotificationType {
    /** Pour les administrateurs : une nouvelle demande de rôle formateur attend une décision. */
    INSTRUCTOR_REQUEST_SUBMITTED,
    INSTRUCTOR_REQUEST_APPROVED,
    INSTRUCTOR_REQUEST_REJECTED,
    /** Pour les administrateurs : un cours a été soumis pour validation (objet = titre, détail = formateur). */
    COURSE_SUBMITTED,
    /** Pour le formateur : son cours est validé et publié (objet = titre). */
    COURSE_APPROVED,
    /** Pour le formateur : son cours est refusé (objet = titre, détail = motif). */
    COURSE_REJECTED,
    /** Pour les administrateurs : un témoignage attend une décision (objet = auteur). */
    TESTIMONIAL_SUBMITTED,
    /** Pour l'auteur : son témoignage est publié. */
    TESTIMONIAL_APPROVED,
    /** Pour l'auteur : son témoignage est refusé ou retiré (détail = motif). */
    TESTIMONIAL_REJECTED,
    /** Invitation à témoigner, une seule fois par compte (détail = profil : LEARNER, INSTRUCTOR, SCHOOL). */
    TESTIMONIAL_INVITE,
    /** Pour le nouveau gestionnaire : la gestion d'une école lui est transmise (objet = nom de l'école). */
    SCHOOL_HANDOVER,
    /** Pour les administrateurs : demande de transfert de licence (objet = école, détail = école destinataire). */
    LICENSE_TRANSFER_SUBMITTED,
    /** Pour le gestionnaire : transfert validé (objet = école destinataire). */
    LICENSE_TRANSFER_APPROVED,
    /** Pour le gestionnaire : transfert refusé (objet = école destinataire, détail = motif). */
    LICENSE_TRANSFER_REJECTED,
    /** Pour le gestionnaire de l'école destinataire : licence reçue (objet = école d'origine). */
    LICENSE_TRANSFER_RECEIVED
}
