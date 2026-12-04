import { HttpErrorResponse } from '@angular/common/http';

/** Message lisible (en français) à partir d'une erreur HTTP. */
export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return 'Connexion impossible. Vérifiez votre connexion Internet et réessayez.';
    const body = err.error;
    if (body && typeof body === 'object' && typeof body.message === 'string') return body.message;
    if (err.status === 413) return 'Fichier trop volumineux.';
    if (err.status >= 500) return 'Le serveur rencontre un problème. Réessayez dans un instant.';
  }
  return 'Une erreur est survenue. Réessayez.';
}

export function errorCode(err: unknown): string | null {
  if (err instanceof HttpErrorResponse && err.error && typeof err.error === 'object') {
    return err.error.code ?? null;
  }
  return null;
}
