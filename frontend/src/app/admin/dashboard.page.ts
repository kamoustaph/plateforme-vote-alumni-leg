import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { Dashboard } from '../core/models';
import { dakarLocalToIso, formatDateTime, formatDateTimeSeconds, formatPercent, isoToDakarLocal } from '../core/time';

/**
 * Tableau de bord : programmation de l'ouverture et de la clôture automatiques, clôture
 * manuelle, suivi en temps réel de la participation (sans aucun résultat intermédiaire),
 * contrôles de paramétrage et remise à zéro après le vote d'essai.
 */
@Component({
  selector: 'app-dashboard',
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="actions split">
      <h1 style="margin:0">Tableau de bord</h1>
      @if (d(); as x) { <span [class]="'badge ' + x.status">{{ statusLabel(x.status) }}</span> }
    </div>
    @if (message()) { <div class="alert success mt" role="status">{{ message() }}</div> }
    @if (error()) { <div class="alert error mt" role="alert">{{ error() }}</div> }

    @if (d(); as x) {
      <section class="stats mt" aria-label="Participation">
        <div class="stat accent"><div class="value">{{ x.participation.voted }}</div><div class="label">votants</div></div>
        <div class="stat"><div class="value">{{ x.participation.registered }}</div><div class="label">électeurs inscrits</div></div>
        <div class="stat"><div class="value">{{ pct(x.participation.rate) }}</div><div class="label">taux de participation</div></div>
        <div class="stat"><div class="value" style="font-size:1.1rem">{{ dt(x.openingAt) }}</div><div class="label">ouverture</div></div>
        <div class="stat"><div class="value" style="font-size:1.1rem">{{ dt(x.closedManuallyAt ?? x.closingAt) }}</div>
          <div class="label">clôture{{ x.closedManuallyAt ? ' (manuelle par ' + x.closedBy + ')' : '' }}</div></div>
      </section>
      <div class="bar" style="height:12px;margin-bottom:.25rem"><span [style.width.%]="x.participation.rate"></span></div>
      <p class="small muted">
        @if (x.status === 'OUVERT') { Actualisation automatique toutes les 10 secondes · }
        Dernière mise à jour : {{ dts(x.serverTime) }} (heure de Dakar).
        Aucun résultat intermédiaire n'est calculé avant la clôture.
      </p>

      @if (x.status === 'CLOS') {
        <div class="alert info">Le scrutin est clos. <a routerLink="/admin/resultats">Voir le dépouillement et les exports →</a></div>
      }

      <div class="grid-2 mt">
        <section class="card">
          <h2>Ouverture et clôture</h2>
          @if (x.status === 'PREPARATION' || x.status === 'PROGRAMME') {
            <p class="small muted">Heures de Dakar. L'ouverture et la clôture se font automatiquement à l'heure programmée.</p>
            <form (ngSubmit)="schedule()">
              <div class="inline-fields">
                <div class="field"><label for="o">Ouverture</label>
                  <input id="o" name="o" type="datetime-local" [(ngModel)]="opening" required></div>
                <div class="field"><label for="c">Clôture</label>
                  <input id="c" name="c" type="datetime-local" [(ngModel)]="closing" required></div>
              </div>
              <div class="actions">
                <button class="btn" type="submit" [disabled]="busy() || !opening || !closing || x.problems.length > 0">
                  {{ x.status === 'PROGRAMME' ? 'Modifier la programmation' : 'Programmer le scrutin' }}
                </button>
                @if (x.status === 'PROGRAMME') {
                  <button class="btn secondary" type="button" (click)="unschedule()" [disabled]="busy()">Annuler la programmation</button>
                }
              </div>
            </form>
          } @else if (x.status === 'OUVERT') {
            <p>Le vote est ouvert jusqu'au <strong>{{ dt(x.closingAt) }}</strong>.</p>
            @if (!confirmClose()) {
              <button class="btn danger" type="button" (click)="confirmClose.set(true)">Clôturer maintenant…</button>
            } @else {
              <div class="alert warning">
                <p><strong>Clôture manuelle anticipée.</strong> Plus aucun électeur ne pourra voter. Cette action est définitive et journalisée.</p>
                <div class="actions">
                  <button class="btn danger" type="button" (click)="close()" [disabled]="busy()">Confirmer la clôture</button>
                  <button class="btn secondary" type="button" (click)="confirmClose.set(false)">Annuler</button>
                </div>
              </div>
            }
          } @else {
            <p>Scrutin ouvert le {{ dt(x.openingAt) }} et clos le {{ dt(x.closedManuallyAt ?? x.closingAt) }}.</p>
          }
        </section>

        <section class="card">
          <h2>Contrôles de paramétrage</h2>
          @if (x.status === 'PREPARATION' || x.status === 'PROGRAMME') {
            @if (x.problems.length === 0) {
              <div class="alert success">Paramétrage complet : 13 bulletins prêts, liste électorale chargée.</div>
            } @else {
              <div class="alert error"><strong>À corriger avant de programmer :</strong>
                <ul>@for (p of x.problems; track p) { <li>{{ p }}</li> }</ul></div>
            }
            @if (x.warnings.length) {
              <div class="alert warning"><strong>Points d'attention :</strong>
                <ul>@for (w of x.warnings; track w) { <li>{{ w }}</li> }</ul></div>
            }
            <p class="small muted">Avant l'ouverture : organiser un vote d'essai, remettre à zéro, puis faire valider le paramétrage par le Comité électoral.</p>
          } @else {
            <p class="muted">Paramétrage verrouillé pendant et après le scrutin.</p>
          }
          @if (x.status === 'PREPARATION' || x.status === 'PROGRAMME') {
            <form class="mt" (ngSubmit)="saveTitle()">
              <div class="field"><label for="t">Intitulé du scrutin</label>
                <input id="t" name="t" type="text" [(ngModel)]="title"></div>
              <button class="btn secondary small" type="submit" [disabled]="busy() || !title.trim()">Enregistrer l'intitulé</button>
            </form>
          }
        </section>
      </div>

      @if (x.status !== 'OUVERT') {
        <section class="card danger-zone mt">
          <h2>Remise à zéro (après le vote d'essai)</h2>
          <p>Supprime tous les bulletins, les codes et les émargements, et efface la programmation.
            Les postes, candidat(e)s, photos, comptes et le journal sont conservés.</p>
          <form (ngSubmit)="reset()">
            <label class="checkbox"><input type="checkbox" name="dv" [(ngModel)]="deleteVoters"> Supprimer aussi la liste électorale (faux électeurs de l'essai)</label>
            <div class="field mt">
              <label for="rz">Pour confirmer, saisissez <code>REMISE A ZERO</code></label>
              <input id="rz" name="rz" type="text" [(ngModel)]="resetConfirm" autocomplete="off">
            </div>
            <button class="btn danger" type="submit" [disabled]="busy() || resetConfirm !== 'REMISE A ZERO'">Remettre la plateforme à zéro</button>
          </form>
        </section>
      }
    } @else if (!error()) {
      <p class="muted">Chargement…</p>
    }
  `,
})
export class DashboardPage implements OnInit {
  private readonly api = inject(Api);
  private readonly destroyRef = inject(DestroyRef);
  readonly d = signal<Dashboard | null>(null);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly busy = signal(false);
  readonly confirmClose = signal(false);
  readonly open = computed(() => this.d()?.status === 'OUVERT');
  opening = '';
  closing = '';
  title = '';
  deleteVoters = false;
  resetConfirm = '';
  readonly dt = formatDateTime;
  readonly dts = formatDateTimeSeconds;
  readonly pct = formatPercent;

  ngOnInit(): void {
    this.load(true);
    const timer = setInterval(() => { if (this.open()) this.load(false); }, 10000);
    this.destroyRef.onDestroy(() => clearInterval(timer));
  }

  load(fillForm: boolean): void {
    this.api.dashboard().subscribe({
      next: d => {
        this.d.set(d);
        if (fillForm) {
          this.opening = isoToDakarLocal(d.openingAt);
          this.closing = isoToDakarLocal(d.closingAt);
          this.title = d.title;
        }
      },
      error: e => this.error.set(errorMessage(e)),
    });
  }

  statusLabel(s: string): string {
    return { PREPARATION: 'En préparation', PROGRAMME: 'Ouverture programmée', OUVERT: 'Vote ouvert', CLOS: 'Scrutin clos' }[s] ?? s;
  }

  private run(obs: import('rxjs').Observable<unknown>, success: string, after?: () => void): void {
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    obs.subscribe({
      next: r => {
        this.busy.set(false);
        this.message.set(success);
        if (r && typeof r === 'object' && 'status' in r) this.d.set(r as Dashboard);
        after?.();
      },
      error: e => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  schedule(): void {
    const o = dakarLocalToIso(this.opening);
    const c = dakarLocalToIso(this.closing);
    if (!o || !c) return;
    this.run(this.api.schedule(o, c), 'Scrutin programmé.');
  }

  unschedule(): void {
    this.run(this.api.unschedule(), 'Programmation annulée.');
  }

  close(): void {
    this.confirmClose.set(false);
    this.run(this.api.closeNow(), 'Scrutin clos. Les résultats sont disponibles.');
  }

  saveTitle(): void {
    this.run(this.api.updateTitle(this.title.trim()), 'Intitulé enregistré.');
  }

  reset(): void {
    this.run(this.api.reset(this.resetConfirm, this.deleteVoters), 'La plateforme a été remise à zéro.', () => {
      this.resetConfirm = '';
      this.deleteVoters = false;
      this.load(true);
    });
  }
}
