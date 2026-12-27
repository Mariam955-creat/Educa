package com.educa.backend.school;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.notification.NotificationService;
import com.educa.backend.notification.NotificationType;
import com.educa.backend.school.dto.LicenseTransferDto;
import com.educa.backend.user.UserService;

/**
 * Transfert de licence : une école qui arrête demande que le temps et les places restants de sa licence en cours
 * passent à une autre école (désignée par son code). L'administration valide (contre la revente de licences) :
 * la licence d'origine s'arrête, l'école destinataire reçoit une licence jusqu'à la même date, les élèves de l'école
 * d'origine sont archivés (progression gardée).
 */
@Service
public class LicenseTransferService {

    private final LicenseTransferRepository transfers;
    private final SchoolRepository schools;
    private final SchoolLicenseRepository licenses;
    private final SchoolStudentService studentService;
    private final UserService userService;
    private final NotificationService notifications;

    public LicenseTransferService(LicenseTransferRepository transfers, SchoolRepository schools,
            SchoolLicenseRepository licenses, SchoolStudentService studentService, UserService userService,
            NotificationService notifications) {
        this.transfers = transfers;
        this.schools = schools;
        this.licenses = licenses;
        this.studentService = studentService;
        this.userService = userService;
        this.notifications = notifications;
    }

    // ---------- gestionnaire ----------

    @Transactional(readOnly = true)
    public Optional<LicenseTransferDto> latest(Long managerId) {
        return transfers.findFirstByFromSchoolIdOrderByCreatedAtDesc(managed(managerId).getId()).map(this::toDto);
    }

    @Transactional
    public LicenseTransferDto request(Long managerId, String targetCode, String reason) {
        School from = managed(managerId);
        if (transfers.existsByFromSchoolIdAndStatus(from.getId(), LicenseTransferStatus.PENDING)) {
            throw new ConflictException("Une demande de transfert est déjà en attente pour votre école");
        }
        SchoolLicense license = currentLicense(from.getId())
                .orElseThrow(() -> new ConflictException("Votre école n'a pas de licence en cours à transférer"));
        if (license.getSource() == LicenseSource.TRIAL) {
            throw new ConflictException("Un essai gratuit ne peut pas être transféré");
        }
        School to = schools.findByCodeIgnoreCase(targetCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Aucune école avec le code « " + targetCode.trim() + " »"));
        if (to.getId().equals(from.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Indiquez le code d'une autre école");
        }
        if (to.getStatus() != SchoolStatus.ACTIVE) {
            throw new ConflictException("L'école « " + to.getName() + " » est suspendue");
        }
        LicenseTransfer transfer = new LicenseTransfer();
        transfer.setLicense(license);
        transfer.setFromSchool(from);
        transfer.setToSchool(to);
        transfer.setRequestedBy(managerId);
        transfer.setReason(blankToNull(reason));
        transfers.save(transfer);
        for (Long admin : userService.activeAdminIds()) {
            notifications.notify(admin, NotificationType.LICENSE_TRANSFER_SUBMITTED, from.getName(), to.getName(),
                    "/admin/licenses");
        }
        return toDto(transfer);
    }

    @Transactional
    public void cancel(Long managerId) {
        transfers.findFirstByFromSchoolIdOrderByCreatedAtDesc(managed(managerId).getId())
                .filter(t -> t.getStatus() == LicenseTransferStatus.PENDING)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune demande de transfert en attente"))
                .setStatus(LicenseTransferStatus.CANCELLED);
    }

    // ---------- administration ----------

    @Transactional(readOnly = true)
    public List<LicenseTransferDto> list(LicenseTransferStatus status) {
        List<LicenseTransfer> list = status != null ? transfers.findByStatusOrderByCreatedAtAsc(status)
                : transfers.findAllByOrderByCreatedAtDesc();
        return list.stream().map(this::toDto).toList();
    }

    @Transactional
    public LicenseTransferDto approve(Long id) {
        LicenseTransfer transfer = pending(id);
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        SchoolLicense source = transfer.getLicense();
        if (!source.isCurrent(now)) {
            throw new ConflictException("Cette licence n'est plus en cours : refusez la demande");
        }
        School to = transfer.getToSchool();
        if (to.getStatus() != SchoolStatus.ACTIVE) {
            throw new ConflictException("L'école « " + to.getName() + " » est suspendue");
        }
        SchoolLicense received = new SchoolLicense();
        received.setSchool(to);
        received.setPlan(source.getPlan());
        received.setSeats(source.getSeats());
        received.setStartsAt(now);
        received.setEndsAt(source.getEndsAt());
        // déjà payée par l'école d'origine : pas de nouveau chiffre d'affaires
        received.setPrice(java.math.BigDecimal.ZERO);
        received.setSource(LicenseSource.TRANSFER);
        received.setNote("Transférée depuis " + transfer.getFromSchool().getName());
        licenses.save(received);

        source.setEndsAt(now);
        source.setNote(join(source.getNote(), "Transférée vers " + to.getName()));
        studentService.archiveAll(transfer.getFromSchool().getId());

        transfer.setStatus(LicenseTransferStatus.APPROVED);
        transfer.setNewLicenseId(received.getId());
        transfer.setDecidedAt(now);
        notifyManager(transfer.getFromSchool(), NotificationType.LICENSE_TRANSFER_APPROVED, to.getName(), null);
        notifyManager(to, NotificationType.LICENSE_TRANSFER_RECEIVED, transfer.getFromSchool().getName(), null);
        return toDto(transfer);
    }

    @Transactional
    public LicenseTransferDto reject(Long id, String reason) {
        LicenseTransfer transfer = pending(id);
        transfer.setStatus(LicenseTransferStatus.REJECTED);
        transfer.setAdminReason(blankToNull(reason));
        transfer.setDecidedAt(Instant.now());
        notifyManager(transfer.getFromSchool(), NotificationType.LICENSE_TRANSFER_REJECTED,
                transfer.getToSchool().getName(), transfer.getAdminReason());
        return toDto(transfer);
    }

    // ---------- outils ----------

    private School managed(Long managerId) {
        return schools.findByManagerUserId(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Vous ne gérez aucune école"));
    }

    private LicenseTransfer pending(Long id) {
        LicenseTransfer transfer = transfers.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de transfert introuvable"));
        if (transfer.getStatus() != LicenseTransferStatus.PENDING) {
            throw new ConflictException("Cette demande a déjà été traitée");
        }
        return transfer;
    }

    /** Licence en cours (la plus grande si plusieurs se chevauchent). */
    private Optional<SchoolLicense> currentLicense(Long schoolId) {
        Instant now = Instant.now();
        return licenses.findBySchoolIdOrderByStartsAtDesc(schoolId).stream()
                .filter(license -> license.isCurrent(now))
                .max(Comparator.comparingInt(SchoolLicense::getSeats).thenComparing(SchoolLicense::getEndsAt));
    }

    private void notifyManager(School school, NotificationType type, String subject, String detail) {
        if (school.getManagerUserId() != null) {
            notifications.notify(school.getManagerUserId(), type, subject, detail, "/my-school");
        }
    }

    private LicenseTransferDto toDto(LicenseTransfer t) {
        return new LicenseTransferDto(t.getId(), t.getFromSchool().getId(), t.getFromSchool().getName(),
                t.getFromSchool().getCode(), t.getToSchool().getId(), t.getToSchool().getName(), t.getToSchool().getCode(),
                t.getLicense().getSeats(), t.getLicense().getEndsAt(), t.getReason(), t.getStatus(), t.getAdminReason(),
                t.getCreatedAt(), t.getDecidedAt());
    }

    private static String join(String note, String addition) {
        String joined = note == null || note.isBlank() ? addition : note + " — " + addition;
        return joined.length() > 500 ? joined.substring(0, 500) : joined;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
