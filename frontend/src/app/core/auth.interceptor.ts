import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { AdminSession } from './admin-session.service';
import { VoterSession } from './voter-session.service';

/**
 * Ajoute le jeton adapté (administrateur ou électeur) et renvoie vers la page de
 * connexion lorsque la session a expiré.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const admin = inject(AdminSession);
  const voter = inject(VoterSession);
  const router = inject(Router);
  const isAdmin = req.url.startsWith('/api/admin/') && !req.url.startsWith('/api/admin/auth/');
  const isVoter = req.url.startsWith('/api/voter/') && !req.url.startsWith('/api/voter/otp/');
  const token = isAdmin ? admin.token() : isVoter ? voter.token() : null;
  const authReq = token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
  return next(authReq).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse && err.status === 401) {
        if (isAdmin) {
          admin.logout();
          router.navigate(['/admin/connexion'], { queryParams: { expire: 1 } });
        } else if (isVoter) {
          voter.clear();
          router.navigate(['/connexion'], { queryParams: { expire: 1 } });
        }
      }
      return throwError(() => err);
    }),
  );
};
