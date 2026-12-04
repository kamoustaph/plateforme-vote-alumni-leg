import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api, saveBlob } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { ImportReport, Page, VoterView } from '../core/models';

interface VoterForm { firstName: string; lastName: string; whatsapp: string; email: string; }

/**
 * Liste électorale : prénom(s), nom, numéro WhatsApp et adresse e-mail de chaque membre
 * autorisé à voter. Import depuis un tableur (.xlsx, .xls, .csv). Ces contacts ne sont
 * visibles que des administrateurs et ne servent qu'au vote.
 */
@Component({
  selector: 'app-voters',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Liste électorale</h1>
    @if (message()) { <div class="alert success" role="status">{{ message() }}</div> }
    @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

    <div class="grid-2">
      <section class="card">
        <h2>Importer depuis un tableur</h2>
        <p class="small muted">Colonnes attendues (1<sup>re</sup> ligne) : <strong>Prénom(s)</strong>, <strong>Nom</strong>,
          <strong>Numéro WhatsApp</strong>, <strong>Adresse e-mail</strong>. Formats : .xlsx, .xls ou .csv.
          Les numéros sénégalais à 9 chiffres reçoivent l'indicatif +221 ; indiquez l'indicatif pour la diaspora.
          L'import est « tout ou rien » : en cas d'erreur, rien n'est importé et les lignes à corriger sont listées.</p>
        <div class="field">
          <label for="mode">Mode</label>
          <select id="mode" name="mode" [(ngModel)]="mode">
            <option value="REMPLACER">Remplacer toute la liste</option>
            <option value="AJOUTER">Ajouter à la liste existante</option>
          </select>
        </div>
        <div class="actions">
          <label class="btn" style="margin:0">
            {{ busy() ? 'Import en cours…' : 'Choisir le fichier…' }}
            <input type="file" class="sr-only" accept=".xlsx,.xls,.csv,text/csv" (change)="importFile($event)" [disabled]="busy()">
          </label>
          <button class="btn link" type="button" (click)="template()">Télécharger le modèle</button>
        </div>
        @if (report(); as r) {
          @if (r.success) {
            <div class="alert success mt">{{ r.imported }} électeur(s) importé(s). Total : {{ r.totalAfter }}.</div>
          } @else {
            <div class="alert error mt"><strong>Aucun électeur importé.</strong> Corrigez le fichier :
              <ul>@for (er of r.errors; track $index) { <li>@if (er.line) { Ligne {{ er.line }} : } {{ er.message }}</li> }</ul>
            </div>
          }
        }
      </section>

      <section class="card">
        <h2>{{ editingId() ? 'Modifier un électeur' : 'Ajouter un électeur' }}</h2>
        <form (ngSubmit)="save()">
          <div class="inline-fields">
            <div class="field"><label for="vf">Prénom(s)</label><input id="vf" name="vf" type="text" [(ngModel)]="form.firstName" required></div>
            <div class="field"><label for="vl">Nom</label><input id="vl" name="vl" type="text" [(ngModel)]="form.lastName" required></div>
          </div>
          <div class="inline-fields">
            <div class="field"><label for="vw">Numéro WhatsApp</label><input id="vw" name="vw" type="tel" [(ngModel)]="form.whatsapp" placeholder="+221 77 123 45 67"></div>
            <div class="field"><label for="ve">Adresse e-mail</label><input id="ve" name="ve" type="email" [(ngModel)]="form.email"></div>
          </div>
          <div class="actions">
            <button class="btn" type="submit" [disabled]="busy() || !form.firstName || !form.lastName">{{ editingId() ? 'Enregistrer' : 'Ajouter' }}</button>
            @if (editingId()) { <button class="btn secondary" type="button" (click)="cancelEdit()">Annuler</button> }
          </div>
        </form>
      </section>
    </div>

    <section class="card">
      <div class="actions split">
        <h2 style="margin:0">{{ page()?.total ?? 0 }} électeur(s) inscrit(s)</h2>
        <input type="search" [(ngModel)]="q" (ngModelChange)="search()" placeholder="Rechercher (nom, e-mail, numéro)" aria-label="Rechercher" style="max-width:320px">
      </div>
      <div class="table-wrap mt">
        <table>
          <thead><tr><th>Prénom(s)</th><th>Nom</th><th>WhatsApp</th><th>E-mail</th><th>A voté</th><th></th></tr></thead>
          <tbody>
            @for (v of page()?.items ?? []; track v.id) {
              <tr>
                <td>{{ v.firstName }}</td><td>{{ v.lastName }}</td>
                <td class="nowrap">{{ v.whatsapp ?? '—' }}</td><td>{{ v.email ?? '—' }}</td>
                <td>@if (v.hasVoted) { <span class="badge green">Oui</span> } @else { <span class="muted">Non</span> }</td>
                <td class="nowrap">
                  <button class="btn link small" type="button" (click)="edit(v)">Modifier</button>
                  <button class="btn link small" style="color:var(--red)" type="button" (click)="remove(v)">Supprimer</button>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="6" class="muted center">Aucun électeur.</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (page(); as p) {
        @if (p.total > p.size) {
          <div class="actions split mt">
            <button class="btn secondary small" type="button" [disabled]="p.page === 0" (click)="goto(p.page - 1)">← Précédent</button>
            <span class="small muted">Page {{ p.page + 1 }} / {{ pages(p) }}</span>
            <button class="btn secondary small" type="button" [disabled]="p.page + 1 >= pages(p)" (click)="goto(p.page + 1)">Suivant →</button>
          </div>
        }
      }
    </section>
  `,
})
export class VotersPage implements OnInit {
  private readonly api = inject(Api);
  readonly page = signal<Page<VoterView> | null>(null);
  readonly report = signal<ImportReport | null>(null);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly busy = signal(false);
  readonly editingId = signal<number | null>(null);
  mode: 'REMPLACER' | 'AJOUTER' = 'REMPLACER';
  q = '';
  form: VoterForm = { firstName: '', lastName: '', whatsapp: '', email: '' };
  private searchTimer?: ReturnType<typeof setTimeout>;

  ngOnInit(): void {
    this.goto(0);
  }

  pages(p: Page<VoterView>): number {
    return Math.max(1, Math.ceil(p.total / p.size));
  }

  goto(n: number): void {
    this.api.voters(this.q, n).subscribe({ next: p => this.page.set(p), error: e => this.error.set(errorMessage(e)) });
  }

  search(): void {
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => this.goto(0), 250);
  }

  importFile(ev: Event): void {
    const input = ev.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (this.mode === 'REMPLACER' && (this.page()?.total ?? 0) > 0
        && !confirm('Remplacer toute la liste électorale actuelle par ce fichier ?')) return;
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    this.report.set(null);
    this.api.importVoters(file, this.mode).subscribe({
      next: r => { this.busy.set(false); this.report.set(r); this.goto(0); },
      error: e => { this.busy.set(false); this.error.set(errorMessage(e)); },
    });
  }

  template(): void {
    this.api.download('/api/admin/voters/template.csv').subscribe({
      next: b => saveBlob(b, 'modele-liste-electorale.csv'),
      error: e => this.error.set(errorMessage(e)),
    });
  }

  edit(v: VoterView): void {
    this.editingId.set(v.id);
    this.form = { firstName: v.firstName, lastName: v.lastName, whatsapp: v.whatsapp ?? '', email: v.email ?? '' };
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  cancelEdit(): void {
    this.editingId.set(null);
    this.form = { firstName: '', lastName: '', whatsapp: '', email: '' };
  }

  save(): void {
    this.busy.set(true);
    this.error.set(null);
    const id = this.editingId();
    const body = { ...this.form, whatsapp: this.form.whatsapp || null, email: this.form.email || null };
    const obs = id ? this.api.updateVoter(id, body) : this.api.createVoter(body);
    obs.subscribe({
      next: () => {
        this.busy.set(false);
        this.message.set(id ? 'Électeur modifié.' : 'Électeur ajouté.');
        this.cancelEdit();
        this.goto(this.page()?.page ?? 0);
      },
      error: e => { this.busy.set(false); this.error.set(errorMessage(e)); },
    });
  }

  remove(v: VoterView): void {
    if (!confirm(`Supprimer ${v.firstName} ${v.lastName} de la liste électorale ?`)) return;
    this.api.deleteVoter(v.id).subscribe({
      next: () => { this.message.set('Électeur supprimé.'); this.goto(this.page()?.page ?? 0); },
      error: e => this.error.set(errorMessage(e)),
    });
  }
}
