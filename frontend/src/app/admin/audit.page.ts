import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { AuditEntry, Page } from '../core/models';
import { formatDateTimeSeconds } from '../core/time';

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
};

/** Journal des actions des administrateurs (connexions, modifications, ouverture, clôture). */
@Component({
  selector: 'app-audit',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="actions split">
      <h1 style="margin:0">Journal des actions</h1>
      <button class="btn secondary small" type="button" (click)="goto(0)">Actualiser</button>
    </div>
    <p class="muted">Trace des connexions et des actions des administrateurs. Il ne contient jamais le contenu des votes.</p>
    @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
    <div class="table-wrap card" style="padding:0">
      <table>
        <thead><tr><th>Date et heure (Dakar)</th><th>Auteur</th><th>Action</th><th>Détails</th><th>Adresse IP</th></tr></thead>
        <tbody>
          @for (e of page()?.items ?? []; track e.id) {
            <tr>
              <td class="nowrap">{{ dts(e.at) }}</td>
              <td>{{ e.actor }}</td>
              <td><span class="badge" [class.red]="e.action.includes('ECHEC') || e.action.includes('VERROUILLE') || e.action === 'REMISE_A_ZERO'">{{ label(e.action) }}</span></td>
              <td class="small">{{ e.details ?? '' }}</td>
              <td class="small muted nowrap">{{ e.ipAddress ?? '' }}</td>
            </tr>
          } @empty {
            <tr><td colspan="5" class="center muted">Aucune entrée.</td></tr>
          }
        </tbody>
      </table>
    </div>
    @if (page(); as p) {
      @if (p.total > p.size) {
        <div class="actions split">
          <button class="btn secondary small" type="button" [disabled]="p.page === 0" (click)="goto(p.page - 1)">← Plus récentes</button>
          <span class="small muted">Page {{ p.page + 1 }}</span>
          <button class="btn secondary small" type="button" [disabled]="(p.page + 1) * p.size >= p.total" (click)="goto(p.page + 1)">Plus anciennes →</button>
        </div>
      }
    }
  `,
})
export class AuditPage implements OnInit {
  private readonly api = inject(Api);
  readonly page = signal<Page<AuditEntry> | null>(null);
  readonly error = signal<string | null>(null);
  readonly dts = formatDateTimeSeconds;

  ngOnInit(): void {
    this.goto(0);
  }

  goto(n: number): void {
    this.api.audit(n).subscribe({ next: p => this.page.set(p), error: e => this.error.set(errorMessage(e)) });
  }

  label(a: string): string {
    return LABELS[a] ?? a;
  }
}
