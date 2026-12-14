import { ActivatedRoute } from '@angular/router';

/** Page où revenir après la connexion (`?returnUrl=/cart`) ; chemins internes uniquement. */
export function returnUrl(route: ActivatedRoute): string | null {
  const url = route.snapshot.queryParamMap.get('returnUrl');
  return url && /^\/(?![/\\])/.test(url) ? url : null;
}
