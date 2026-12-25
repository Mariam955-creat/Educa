import { Pipe, PipeTransform, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

import { GradeLevel } from '../courses/course.models';

/**
 * Libellé d'un niveau scolaire dans la langue de l'interface ({@code gradeLevels.<CODE>}), ou son nom enregistré
 * pour un niveau ajouté par l'admin sans traduction. Impur : suit le changement de langue, comme {@code translate}.
 */
@Pipe({ name: 'gradeLevel', pure: false })
export class GradeLevelPipe implements PipeTransform {
  private readonly translate = inject(TranslateService);

  transform(level: Pick<GradeLevel, 'code' | 'name'> | null | undefined): string {
    if (!level) return '';
    const key = `gradeLevels.${level.code}`;
    const label = this.translate.instant(key);
    return label === key ? level.name : label;
  }
}
