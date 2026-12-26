import { Injectable, inject, signal } from '@angular/core';

import { AdminApiService } from '../../core/admin/admin-api.service';
import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';

/**
 * Éléments en attente de modération : demandes de rôle formateur, cours soumis,
 * ouvertures aux écoles à confirmer et témoignages à relire. Alimente les pastilles du menu
 * admin ; rafraîchi à l'ouverture de l'espace admin et après chaque décision.
 */
@Injectable({ providedIn: 'root' })
export class ModerationCountService {
  private readonly api = inject(AdminApiService);
  private readonly testimonialApi = inject(TestimonialApiService);

  readonly instructorRequests = signal(0);
  readonly courseReviews = signal(0);
  readonly schoolAccess = signal(0);
  readonly testimonials = signal(0);

  refresh(): void {
    this.api.instructorRequestCount().subscribe({
      next: (res) => this.instructorRequests.set(res.pending),
      error: () => undefined,
    });
    this.api.courseReviewCount().subscribe({
      next: (res) => {
        this.courseReviews.set(res.pending);
        this.schoolAccess.set(res.schoolAccess ?? 0);
      },
      error: () => undefined,
    });
    this.testimonialApi.adminList('PENDING', null, 0, 1).subscribe({
      next: (res) => this.testimonials.set(res.totalElements),
      error: () => undefined,
    });
  }
}
