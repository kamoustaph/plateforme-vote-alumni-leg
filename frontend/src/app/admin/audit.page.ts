import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { AuditEntry, Page } from '../core/models';
import { formatDateTimeSeconds } from '../core/time';
import { Pager } from '../shared/pager';

const LABELS: Record<string, string> = {
  CONNEXION: 'Connexion', CONNEXION_ECHEC: 'Échec de connexion', COMPTE_VERROUILLE: 'Compte verrouillé',
  ADMIN_INITIAL_CREE: 'Compte initial créé', ADMIN_CREE: 'Compte créé', ADMIN_ACTIVE: 'Compte activé',
  ADMIN_DESACTIVE: 'Compte désactivé', MOT_DE_PASSE_MODIFIE: 'Mot de passe modifié',
  MOT_DE_PASSE_REINITIALISE: 'Mot de passe réinitialisé', PROGRAMMATION: 'Programmation du scrutin',
  PROGRAMMATION_ANNULEE: 'Programmation annulée', INTITULE_MODIFIE: 'Intitulé modifié',
  OUVERTURE_AUTOMATIQUE: 'Ouverture automatique', CLOTURE_MANUELLE: 'Clôture manuelle',
  CLOTURE_AUTOMATIQUE: 'Clôture automatique', URNE_SCELLEE: 'Urne scellée', REMISE_A_ZERO: 'Remise à zéro',
  LISTE_ELECTORALE_IMPORTEE: 'Liste électorale importée', ELECTEUR_AJOUTE: 'Électeur ajouté',
  ELECTEUR_MODIFIE: 'Électeur modifié', ELECTEUR_SUPPRIME: 'Électeur supprimé', POSTE_AJOUTE: 'Poste ajouté',
  POSTE_MODIFIE: 'Poste modifié', POSTE_SUPPRIME: 'Poste supprimé', CANDIDAT_AJOUTE: 'Candidat(e) ajouté(e)',
  CANDIDAT_MODIFIE: 'Candidat(e) modifié(e)', CANDIDAT_SUPPRIME: 'Candidat(e) retiré(e)',
  PHOTO_MODIFIEE: 'Photo modifiée', PHOTO_SUPPRIMEE: 'Photo retirée', EXPORT_PDF: 'Export PDF', EXPORT_TABLEUR: 'Export tableur',
  INSCRIPTION_CONFIRMEE: 'Inscription confirmée', INSCRIPTIONS_OUVERTES: 'Inscriptions ouvertes',
  INSCRIPTIONS_FERMEES: 'Inscriptions fermées', EXPORT_INSCRITS: 'Export des inscrits',
};

const RED = ['CONNEXION_ECHEC', 'COMPTE_VERROUILLE', 'REMISE_A_ZERO', 'ELECTEUR_SUPPRIME', 'CLOTURE_MANUELLE', 'INSCRIPTIONS_FERMEES'];
const GREEN = ['INSCRIPTION_CONFIRMEE', 'OUVERTURE_AUTOMATIQUE', 'URNE_SCELLEE', 'INSCRIPTIONS_OUVERTES'];

/** Journal des actions (connexions, inscriptions, modifications, ouverture, clôture), paginé et filtrable. */
@Component({
  selector: 'app-audit',
  imports: [FormsModule, Pager],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="toolbar">
      <h1 style="margin:0">Journal des actions</h1>
      <button class="btn secondary small" type="button" (click)="goto(0)" [disabled]="loading()">↻ Actualiser</button>
    </div>
    <p class="muted">Trace des connexions, des inscriptions et des actions des administrateurs. Il ne contient jamais le contenu des votes.</p>
    @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

    <section class="card">
      <div class="toolbar">
        <input class="grow" type="search" [(ngModel)]="q" (ngModelChange)="search()" placeholder="Rechercher (auteur, détails, adresse IP)" aria-label="Rechercher dans le journal">
        <select [(ngModel)]="action" (ngModelChange)="goto(0)" aria-label="Type d'action" style="width:auto">
          <option value="">Toutes les actions</option>
          @for (a of actions(); track a) { <option [value]="a">{{ label(a) }}</option> }
        </select>
        <select [(ngModel)]="size" (ngModelChange)="goto(0)" aria-label="Lignes par page" style="width:auto">
          <option [ngValue]="25">25 par page</option>
          <option [ngValue]="50">50 par page</option>
          <option [ngValue]="100">100 par page</option>
        </select>
      </div>
      @if (q || action) {
        <p class="small mt" style="margin-bottom:0">Filtre actif · <button class="btn link small" type="button" (click)="clearFilters()">Tout afficher</button></p>
      }
      <div class="table-wrap mt" [style.opacity]="loading() ? .55 : 1" style="transition:opacity .2s">
        <table>
          <thead><tr><th>Date et heure (Dakar)</th><th>Auteur</th><th>Action</th><th>Détails</th><th>Adresse IP</th></tr></thead>
          <tbody>
            @for (e of page()?.items ?? []; track e.id) {
              <tr>
                <td class="nowrap">{{ dts(e.at) }}</td>
                <td>{{ e.actor }}</td>
                <td><span class="badge" [class.red]="isRed(e.action)" [class.green]="isGreen(e.action)">{{ label(e.action) }}</span></td>
                <td class="small">{{ e.details ?? '' }}</td>
                <td class="small muted nowrap">{{ e.ipAddress ?? '' }}</td>
              </tr>
            } @empty {
              <tr><td colspan="5" class="center muted">{{ loading() ? 'Chargement…' : 'Aucune entrée.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (page(); as p) {
        <app-pager [page]="p.page" [size]="p.size" [total]="p.total" (pageChange)="goto($event)" />
      }
    </section>
  `,
})
export class AuditPage implements OnInit {
  private readonly api = inject(Api);
  readonly page = signal<Page<AuditEntry> | null>(null);
  readonly actions = signal<string[]>([]);
  readonly error = signal<string | null>(null);
  readonly loading = signal(false);
  readonly dts = formatDateTimeSeconds;
  q = '';
  action = '';
  size = 25;
  private searchTimer?: ReturnType<typeof setTimeout>;

  ngOnInit(): void {
    this.goto(0);
  }

  goto(n: number): void {
    this.loading.set(true);
    this.api.audit(n, this.size, this.action, this.q.trim()).subscribe({
      next: p => { this.loading.set(false); this.page.set(p); this.error.set(null); },
      error: e => { this.loading.set(false); this.error.set(errorMessage(e)); },
    });
    this.api.auditActions().subscribe({ next: a => this.actions.set(a) });
  }

  search(): void {
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => this.goto(0), 300);
  }

  clearFilters(): void {
    this.q = '';
    this.action = '';
    this.goto(0);
  }

  label(a: string): string {
    return LABELS[a] ?? a;
  }

  isRed(a: string): boolean {
    return RED.includes(a);
  }

  isGreen(a: string): boolean {
    return GREEN.includes(a);
  }
}
