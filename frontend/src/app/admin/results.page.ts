import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';

import { Api, saveBlob } from '../core/api.service';
import { errorCode, errorMessage } from '../core/errors';
import { Results } from '../core/models';
import { formatDateTime, formatPercent } from '../core/time';

/**
 * Dépouillement : à la clôture, tableau par poste (voix et pourcentages, Pour/Contre/Neutre),
 * gagnant(e)s désigné(e)s automatiquement, égalités signalées, exports PDF et tableur.
 */
@Component({
  selector: 'app-results',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="actions split">
      <h1 style="margin:0">Résultats</h1>
      @if (r()) {
        <div class="actions">
          <button class="btn" type="button" (click)="download('pdf')" [disabled]="busy()">Télécharger le PDF</button>
          <button class="btn secondary" type="button" (click)="download('xlsx')" [disabled]="busy()">Télécharger le tableur</button>
          <button class="btn link" type="button" (click)="load()">Recompter</button>
        </div>
      }
    </div>
    @if (locked()) {
      <div class="alert info mt">Les résultats ne sont disponibles qu'après la clôture du scrutin. Aucun résultat intermédiaire n'est calculé.</div>
    }
    @if (error()) { <div class="alert error mt" role="alert">{{ error() }}</div> }

    @if (r(); as r) {
      <p class="muted mt">{{ r.title }} — ouverture le {{ dt(r.openingAt) }}, clôture le {{ dt(r.closedAt) }}.
        Calculé le {{ dt(r.generatedAt) }}.</p>
      <section class="stats">
        <div class="stat"><div class="value">{{ r.participation.registered }}</div><div class="label">inscrits</div></div>
        <div class="stat accent"><div class="value">{{ r.participation.voted }}</div><div class="label">votants</div></div>
        <div class="stat"><div class="value">{{ pct(r.participation.rate) }}</div><div class="label">participation</div></div>
        <div class="stat"><div class="value">{{ r.totalBallots }}</div><div class="label">bulletins (tous postes)</div></div>
        <div class="stat"><div class="value" [style.color]="r.consistent ? 'var(--green)' : 'var(--red)'">{{ r.consistent ? 'Conforme' : 'Écart' }}</div>
          <div class="label">bulletins par poste = votants</div></div>
      </section>

      @if (r.ties.length) {
        <div class="alert warning"><strong>Égalité signalée</strong> — le Comité électoral tranche :
          <ul>@for (t of r.ties; track t.contestId) { <li>{{ t.decision }}</li> }</ul></div>
      }

      <section class="card">
        <h2>Liste récapitulative des élu(e)s</h2>
        <div class="table-wrap">
          <table>
            <thead><tr><th>Poste</th><th>Élu(e)</th><th class="num">Voix / Pour</th><th class="num">%</th></tr></thead>
            <tbody>
              @for (c of r.contests; track c.contestId) {
                <tr>
                  <td>{{ c.title }}</td>
                  @if (c.elected; as e) {
                    <td><strong>{{ e.firstName }} {{ e.lastName }}</strong></td>
                    <td class="num">{{ e.votes }}</td><td class="num">{{ pct(e.percent) }}</td>
                  } @else {
                    <td colspan="3"><span class="badge red">{{ outcome(c.outcome) }}</span></td>
                  }
                </tr>
              }
            </tbody>
          </table>
        </div>
      </section>

      <h2 class="mt">Résultats détaillés par poste</h2>
      <div class="grid-2">
        @for (c of r.contests; track c.contestId) {
          <section class="card">
            <h3>{{ c.title }}</h3>
            <p class="small muted">{{ c.voters }} votant(s) pour ce poste</p>
            <table>
              @if (c.type === 'SINGLE_CANDIDATE') {
                <thead><tr><th>{{ c.candidates[0].firstName }} {{ c.candidates[0].lastName }}</th><th class="num">Votes</th><th class="num">%</th><th></th></tr></thead>
                <tbody>
                  @for (a of c.answers; track a.answer) {
                    <tr>
                      <td>{{ label(a.answer) }}@if (a.answer === 'NEUTRE') { <span class="small muted"> (non décisif)</span> }</td>
                      <td class="num">{{ a.votes }}</td><td class="num">{{ pct(a.percent) }}</td>
                      <td style="width:30%"><div class="bar" [class.green]="a.answer === 'POUR'" [class.red]="a.answer === 'CONTRE'" [class.grey]="a.answer === 'NEUTRE'"><span [style.width.%]="a.percent"></span></div></td>
                    </tr>
                  }
                </tbody>
              } @else {
                <thead><tr><th>Candidat(e)</th><th class="num">Voix</th><th class="num">%</th><th></th></tr></thead>
                <tbody>
                  @for (k of c.candidates; track k.candidateId) {
                    <tr [class.winner]="k.winner">
                      <td>{{ k.firstName }} {{ k.lastName }}</td>
                      <td class="num">{{ k.votes }}</td><td class="num">{{ pct(k.percent) }}</td>
                      <td style="width:30%"><div class="bar" [class.green]="k.winner"><span [style.width.%]="k.percent"></span></div></td>
                    </tr>
                  }
                </tbody>
              }
            </table>
            <p class="small mt" [style.color]="c.outcome === 'ELU' ? 'var(--green)' : 'var(--red)'"><strong>{{ c.decision }}</strong></p>
          </section>
        }
      </div>
      <p class="small muted">Règles : candidat(e) unique élu(e) si Pour &gt; Contre (strictement), les Neutre sont comptés mais n'entrent pas
        dans la décision. Plusieurs candidat(e)s : le plus grand nombre de voix l'emporte ; en cas d'égalité, le Comité électoral tranche.
        Pourcentages calculés sur le nombre de votants du poste. Le tableur contient les bulletins anonymes pour un recomptage indépendant.</p>
    }
  `,
})
export class ResultsPage implements OnInit {
  private readonly api = inject(Api);
  readonly r = signal<Results | null>(null);
  readonly locked = signal(false);
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  readonly dt = formatDateTime;
  readonly pct = formatPercent;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.error.set(null);
    this.api.results().subscribe({
      next: r => { this.r.set(r); this.locked.set(false); },
      error: e => {
        if (errorCode(e) === 'RESULTS_LOCKED') this.locked.set(true);
        else this.error.set(errorMessage(e));
      },
    });
  }

  label(a: string): string {
    return a === 'POUR' ? 'Pour' : a === 'CONTRE' ? 'Contre' : 'Neutre';
  }

  outcome(o: string): string {
    return o === 'EGALITE' ? 'Égalité — le Comité électoral tranche' : o === 'AUCUN_VOTE' ? 'Aucun vote' : 'Non élu(e)';
  }

  download(kind: 'pdf' | 'xlsx'): void {
    this.busy.set(true);
    this.api.download(`/api/admin/results/export.${kind}`).subscribe({
      next: b => { this.busy.set(false); saveBlob(b, `resultats-election-bureau-central.${kind}`); },
      error: e => { this.busy.set(false); this.error.set(errorMessage(e)); },
    });
  }
}
