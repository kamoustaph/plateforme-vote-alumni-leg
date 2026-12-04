import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AdminSession } from '../core/admin-session.service';
import { BrandHeader } from '../shared/brand-header';

@Component({
  selector: 'app-admin-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, BrandHeader],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header>
      <div class="small" style="text-align:right">
        <div><strong>{{ session.data()?.fullName }}</strong></div>
        <button class="btn link small" type="button" (click)="logout()">Se déconnecter</button>
      </div>
    </app-brand-header>
    <nav class="admin-nav" aria-label="Administration">
      <div class="inner">
        <a routerLink="tableau-de-bord" routerLinkActive="active">Tableau de bord</a>
        <a routerLink="candidats" routerLinkActive="active">Candidat(e)s</a>
        <a routerLink="liste-electorale" routerLinkActive="active">Liste électorale</a>
        <a routerLink="resultats" routerLinkActive="active">Résultats</a>
        <a routerLink="journal" routerLinkActive="active">Journal</a>
        <a routerLink="comptes" routerLinkActive="active">Comptes</a>
      </div>
    </nav>
    <main class="container wide">
      <router-outlet />
    </main>
  `,
})
export class AdminLayout {
  readonly session = inject(AdminSession);
  private readonly router = inject(Router);

  logout(): void {
    this.session.logout();
    this.router.navigate(['/admin/connexion']);
  }
}
