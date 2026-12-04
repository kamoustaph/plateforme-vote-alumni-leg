import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AdminSession } from './admin-session.service';
import { VoterSession } from './voter-session.service';

export const voterGuard: CanActivateFn = () =>
  inject(VoterSession).isLoggedIn() ? true : inject(Router).createUrlTree(['/connexion']);

export const adminGuard: CanActivateFn = () =>
  inject(AdminSession).isLoggedIn() ? true : inject(Router).createUrlTree(['/admin/connexion']);
