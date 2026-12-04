import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { Dashboard } from '../core/models';
import { dakarLocalToIso, formatDateTime, formatDateTimeSeconds, formatPercent, isoToDakarLocal } from '../core/time';
import { DialogService } from '../shared/dialog.service';
import { ToastService } from '../shared/toast.service';

/**
 * Tableau de bord : inscriptions en ligne, programmation de l'ouverture et de la clôture
 * automatiques, clôture manuelle, suivi en temps réel de la participation (sans aucun
 * résultat intermédiaire), contrôles de paramétrage et remise à zéro après le vote d'essai.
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
    @if (error()) { <div class="alert error mt" role="alert">{{ error() }}</div> }

    @if (d(); as x) {
      <section class="stats mt" aria-label="Participation">
        <div class="stat accent"><div class="value">{{ x.participation.voted }}</div><div class="label">votants</div></div>
        <div class="stat"><div class="value">{{ x.participation.registered }}</div><div class="label">inscrits confirmés</div></div>
        <div class="stat"><div class="value">{{ pct(x.participation.rate) }}</div><div class="label">taux de participation</div></div>
        <div class="stat"><div class="value">{{ x.participation.pending }}</div><div class="label">inscriptions en attente</div></div>
        <div class="stat"><div class="value" style="font-size:1.1rem">{{ dt(x.openingAt) }}</div><div class="label">ouverture</div></div>
        <div class="stat"><div class="value" style="font-size:1.1rem">{{ dt(x.closedManuallyAt ?? x.closingAt) }}</div>
          <div class="label">clôture{{ x.closedManuallyAt ? ' (manuelle par ' + x.closedBy + ')' : '' }}</div></div>
      </section>
      <div class="bar" style="height:12px;margin-bottom:.25rem"><span [style.width.%]="x.participation.rate"></span></div>
      <p class="small muted">
        @if (x.status === 'OUVERT') { Actualisation automatique toutes les 10 secondes · }
        Dernière mise à jour : {{ dts(x.serverTime) }} (heure de Dakar).
        Aucun résultat intermédiaire n'est calculé avant la clôture. Le taux est calculé sur les inscrits confirmés.
      </p>

      @if (x.status === 'CLOS') {
        <div class="alert info">Le scrutin est clos. <a routerLink="/admin/resultats">Voir le dépouillement et les exports →</a></div>
      }

      <div class="grid-2 mt">
        <section class="card">
          <h2>Inscriptions en ligne</h2>
          <div class="toggle-row">
            <div>
              @if (x.registrationOpen) {
                <span class="badge green">Ouvertes</span>
                <p class="small muted" style="margin:.4rem 0 0">Les membres peuvent s'inscrire{{ x.status === 'OUVERT' ? ' et voter aussitôt' : '' }}.</p>
              } @else {
                <span class="badge red">Fermées</span>
                <p class="small muted" style="margin:.4rem 0 0">{{ x.status === 'CLOS' ? 'Le scrutin est clos.' : 'Aucune nouvelle inscription n\\'est acceptée.' }}</p>
              }
            </div>
            @if (x.status !== 'CLOS') {
              <button class="btn small" [class.secondary]="x.registrationOpen" type="button" (click)="toggleRegistration(x)" [disabled]="busy()">
                {{ x.registrationOpen ? 'Fermer les inscriptions' : 'Rouvrir les inscriptions' }}
              </button>
            }
          </div>
          <p class="small mt" style="margin-bottom:0"><a routerLink="/admin/inscrits">Voir la base des inscrits →</a></p>
        </section>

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
            <button class="btn danger" type="button" (click)="close()" [disabled]="busy()">Clôturer maintenant…</button>
          } @else {
            <p>Scrutin ouvert le {{ dt(x.openingAt) }} et clos le {{ dt(x.closedManuallyAt ?? x.closingAt) }}.</p>
          }
        </section>
      </div>

      <section class="card">
        <h2>Contrôles de paramétrage</h2>
        @if (x.status === 'PREPARATION' || x.status === 'PROGRAMME') {
          @if (x.problems.length === 0) {
            <div class="alert success">Paramétrage complet : les 13 bulletins sont prêts. Les membres s'inscrivent en ligne.</div>
          } @else {
            <div class="alert error"><strong>À corriger avant de programmer :</strong>
              <ul>@for (p of x.problems; track p) { <li>{{ p }}</li> }</ul></div>
          }
          @if (x.warnings.length) {
            <div class="alert warning"><strong>Points d'attention :</strong>
              <ul>@for (w of x.warnings; track w) { <li>{{ w }}</li> }</ul></div>
          }
          <p class="small muted">Avant l'ouverture : organiser un vote d'essai, remettre à zéro, puis faire valider le paramétrage par le Comité électoral.</p>
          <form class="mt" (ngSubmit)="saveTitle()">
            <div class="field"><label for="t">Intitulé du scrutin</label>
              <input id="t" name="t" type="text" [(ngModel)]="title"></div>
            <button class="btn secondary small" type="submit" [disabled]="busy() || !title.trim()">Enregistrer l'intitulé</button>
          </form>
        } @else {
          <p class="muted" style="margin:0">Paramétrage verrouillé pendant et après le scrutin.</p>
        }
      </section>

      @if (x.status !== 'OUVERT') {
        <section class="card danger-zone">
          <h2>Remise à zéro (après le vote d'essai)</h2>
          <p>Supprime tous les bulletins, les codes et les émargements, efface la programmation et rouvre les inscriptions.
            Les postes, candidat(e)s, photos, comptes et le journal sont conservés. Les inscrits sont conservés,
            sauf si vous choisissez de supprimer ceux de l'essai.</p>
          <button class="btn danger" type="button" (click)="reset()" [disabled]="busy()">Remettre la plateforme à zéro…</button>
        </section>
      }
    } @else if (!error()) {
      <div class="stats mt">@for (i of [1, 2, 3, 4]; track i) { <div class="skeleton lg"></div> }</div>
    }
  `,
})
export class DashboardPage implements OnInit {
  private readonly api = inject(Api);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  readonly d = signal<Dashboard | null>(null);
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  readonly open = computed(() => this.d()?.status === 'OUVERT');
  opening = '';
  closing = '';
  title = '';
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
        this.error.set(null);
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

  private run(obs: Observable<unknown>, success: string, after?: () => void): void {
    this.busy.set(true);
    obs.subscribe({
      next: r => {
        this.busy.set(false);
        this.toast.success(success);
        if (r && typeof r === 'object' && 'status' in r) this.d.set(r as Dashboard);
        after?.();
      },
      error: e => {
        this.busy.set(false);
        this.toast.error(errorMessage(e));
      },
    });
  }

  async toggleRegistration(x: Dashboard): Promise<void> {
    const closing = x.registrationOpen;
    const ok = await this.dialog.confirm(closing ? {
      title: 'Fermer les inscriptions ?',
      message: 'Plus aucun membre ne pourra s\'inscrire. Les inscriptions non encore confirmées ne pourront plus l\'être.\n'
        + 'Les inscrits confirmés pourront toujours voter. Vous pourrez rouvrir les inscriptions.',
      details: [{ label: 'Inscrits confirmés', value: String(x.participation.registered) },
        { label: 'En attente', value: String(x.participation.pending) }],
      tone: 'danger',
      confirmLabel: 'Fermer les inscriptions',
    } : {
      title: 'Rouvrir les inscriptions ?',
      message: 'Les membres pourront de nouveau s\'inscrire en ligne.',
      confirmLabel: 'Rouvrir',
    });
    if (ok) this.run(this.api.setRegistrationOpen(!closing), closing ? 'Inscriptions fermées.' : 'Inscriptions rouvertes.');
  }

  async schedule(): Promise<void> {
    const o = dakarLocalToIso(this.opening);
    const c = dakarLocalToIso(this.closing);
    if (!o || !c) return;
    const x = this.d();
    const ok = await this.dialog.confirm({
      title: x?.status === 'PROGRAMME' ? 'Modifier la programmation ?' : 'Programmer le scrutin ?',
      message: 'L\'ouverture et la clôture se feront automatiquement aux heures suivantes (heure de Dakar). '
        + 'Pensez à faire valider le paramétrage par le Comité électoral.',
      details: [
        { label: 'Ouverture', value: formatDateTime(o) },
        { label: 'Clôture', value: formatDateTime(c) },
        { label: 'Inscrits confirmés', value: String(x?.participation.registered ?? 0) },
      ],
      icon: '🗓',
      confirmLabel: 'Programmer',
    });
    if (ok) this.run(this.api.schedule(o, c), 'Scrutin programmé.');
  }

  async unschedule(): Promise<void> {
    const ok = await this.dialog.confirm({
      title: 'Annuler la programmation ?',
      message: 'Le scrutin repassera « en préparation » : il ne s\'ouvrira pas automatiquement.',
      tone: 'danger',
      confirmLabel: 'Annuler la programmation',
      cancelLabel: 'Garder',
    });
    if (ok) this.run(this.api.unschedule(), 'Programmation annulée.');
  }

  async close(): Promise<void> {
    const x = this.d();
    const ok = await this.dialog.confirm({
      title: 'Clôturer le scrutin maintenant ?',
      message: 'Clôture manuelle anticipée, sur décision du Comité électoral.\n'
        + 'Plus aucun électeur ne pourra voter. Cette action est définitive et journalisée.',
      details: [
        { label: 'Votants', value: String(x?.participation.voted ?? 0) },
        { label: 'Participation', value: formatPercent(x?.participation.rate) },
      ],
      tone: 'danger',
      requireText: 'CLOTURER',
      confirmLabel: 'Clôturer définitivement',
    });
    if (ok) this.run(this.api.closeNow(), 'Scrutin clos. Les résultats sont disponibles.');
  }

  saveTitle(): void {
    this.run(this.api.updateTitle(this.title.trim()), 'Intitulé enregistré.');
  }

  async reset(): Promise<void> {
    const r = await this.dialog.open({
      title: 'Remettre la plateforme à zéro ?',
      message: 'À faire uniquement après le vote d\'essai, JAMAIS après le vrai scrutin.\n'
        + 'Bulletins, codes, émargements et programmation seront effacés.',
      tone: 'danger',
      checkbox: { label: 'Supprimer aussi tous les inscrits (inscriptions de l\'essai)' },
      requireText: 'REMISE A ZERO',
      confirmLabel: 'Remettre à zéro',
    });
    if (!r) return;
    this.run(this.api.reset('REMISE A ZERO', r.checked), 'La plateforme a été remise à zéro.', () => this.load(true));
  }
}
