import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { CandidateView, ContestView } from '../core/models';
import { Avatar } from '../shared/avatar';
import { DialogService } from '../shared/dialog.service';
import { ToastService } from '../shared/toast.service';

/** Réduit la photo dans le navigateur (≤ 800 px, JPEG) avant l'envoi : rapide même en 3G. */
export async function shrinkImage(file: File, max = 800): Promise<Blob> {
  try {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, max / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    return await new Promise<Blob>((resolve, reject) =>
      canvas.toBlob(b => (b ? resolve(b) : reject(new Error('conversion'))), 'image/jpeg', 0.9));
  } catch {
    return file; // le serveur se charge du recadrage et de la compression
  }
}

/**
 * Préparation des bulletins : ajouter, modifier ou retirer un(e) candidat(e) et sa photo,
 * avant l'ouverture. La photo est recadrée au format carré et allégée (< 300 Ko) par le serveur.
 */
@Component({
  selector: 'app-candidates',
  imports: [FormsModule, Avatar],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Postes et candidat(e)s</h1>
    <p class="muted">13 scrutins conformes à l'annexe du cahier des charges (communiqué n° 3 du 3 décembre 2026).
      Poste à candidat(e) unique : bulletin Pour / Contre / Neutre ; plusieurs candidat(e)s : un seul choix.
      Photos : format carré, visage centré, même cadrage et même fond si possible.</p>
    @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

    @for (c of contests(); track c.id) {
      <section class="card">
        <div class="actions split">
          <div>
            <h2 style="margin:0">{{ c.displayOrder }}. {{ c.title }}</h2>
            @if (c.sector) { <span class="badge">Bureau sectoriel : {{ c.sector }}</span> }
          </div>
          <span class="badge" [class.PROGRAMME]="c.type === 'SINGLE_CANDIDATE'">
            {{ c.type === 'SINGLE_CANDIDATE' ? 'Pour / Contre / Neutre' : c.type === 'MULTI_CANDIDATE' ? 'Un choix parmi ' + c.candidates.length : 'Aucun(e) candidat(e)' }}
          </span>
        </div>

        @for (k of c.candidates; track k.id) {
          <div class="candidate-row">
            <app-avatar [src]="k.photoUrl" [firstName]="k.firstName" [lastName]="k.lastName" />
            @if (editing() === k.id) {
              <form class="grow inline-fields" (ngSubmit)="saveCandidate(k)">
                <input type="text" name="fn" [(ngModel)]="editFirst" placeholder="Prénom(s)" aria-label="Prénom(s)" required>
                <input type="text" name="ln" [(ngModel)]="editLast" placeholder="Nom" aria-label="Nom" required>
                <div class="actions">
                  <button class="btn small" type="submit" [disabled]="busy()">Enregistrer</button>
                  <button class="btn secondary small" type="button" (click)="editing.set(null)">Annuler</button>
                </div>
              </form>
            } @else {
              <div class="grow">
                <strong>{{ k.firstName }} {{ k.lastName }}</strong>
                @if (!k.photoUrl) { <span class="badge red" style="margin-left:.4rem">photo manquante</span> }
              </div>
              <div class="actions">
                <label class="btn secondary small" style="margin:0">
                  {{ k.photoUrl ? 'Changer la photo' : 'Ajouter une photo' }}
                  <input type="file" accept="image/*" class="sr-only" (change)="upload(k, $event)">
                </label>
                @if (k.photoUrl) {
                  <button class="btn link small" type="button" (click)="removePhoto(k)">Retirer la photo</button>
                }
                <button class="btn secondary small" type="button" (click)="startEdit(k)">Modifier</button>
                <button class="btn link small" style="color:var(--red)" type="button" (click)="remove(k)">Retirer</button>
              </div>
            }
          </div>
        }

        <form class="inline-fields mt" (ngSubmit)="add(c)">
          <input type="text" [name]="'f' + c.id" [(ngModel)]="newFirst[c.id]" placeholder="Prénom(s)" aria-label="Prénom(s) du nouveau candidat">
          <input type="text" [name]="'l' + c.id" [(ngModel)]="newLast[c.id]" placeholder="Nom" aria-label="Nom du nouveau candidat">
          <button class="btn secondary" type="submit" [disabled]="busy() || !newFirst[c.id] || !newLast[c.id]">+ Ajouter un(e) candidat(e)</button>
        </form>
      </section>
    } @empty {
      @if (!error()) { <p class="muted">Chargement…</p> }
    }
  `,
})
export class CandidatesPage implements OnInit {
  private readonly api = inject(Api);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  readonly contests = signal<ContestView[]>([]);
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  readonly editing = signal<number | null>(null);
  editFirst = '';
  editLast = '';
  newFirst: Record<number, string> = {};
  newLast: Record<number, string> = {};

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.contests().subscribe({
      next: c => this.contests.set(c),
      error: e => this.error.set(errorMessage(e)),
    });
  }

  private done(msg: string): void {
    this.busy.set(false);
    this.toast.success(msg);
    this.error.set(null);
    this.load();
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(e));
  }

  startEdit(k: CandidateView): void {
    this.editing.set(k.id);
    this.editFirst = k.firstName;
    this.editLast = k.lastName;
  }

  saveCandidate(k: CandidateView): void {
    this.busy.set(true);
    this.api.updateCandidate(k.id, this.editFirst, this.editLast, k.contestId).subscribe({
      next: () => { this.editing.set(null); this.done('Candidat(e) modifié(e).'); },
      error: e => this.fail(e),
    });
  }

  add(c: ContestView): void {
    this.busy.set(true);
    this.api.createCandidate(c.id, this.newFirst[c.id], this.newLast[c.id]).subscribe({
      next: () => {
        this.newFirst[c.id] = '';
        this.newLast[c.id] = '';
        this.done('Candidat(e) ajouté(e).');
      },
      error: e => this.fail(e),
    });
  }

  async remove(k: CandidateView): Promise<void> {
    const ok = await this.dialog.confirm({
      title: 'Retirer ce(tte) candidat(e) ?',
      details: [{ label: 'Candidat(e)', value: `${k.firstName} ${k.lastName}` }],
      message: 'Sa photo sera également supprimée. Cette action est journalisée.',
      tone: 'danger',
      confirmLabel: 'Retirer',
    });
    if (!ok) return;
    this.busy.set(true);
    this.api.deleteCandidate(k.id).subscribe({ next: () => this.done('Candidat(e) retiré(e).'), error: e => this.fail(e) });
  }

  async upload(k: CandidateView, ev: Event): Promise<void> {
    const input = ev.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    this.busy.set(true);
    const blob = await shrinkImage(file);
    this.api.uploadPhoto(k.id, blob).subscribe({
      next: () => this.done(`Photo de ${k.firstName} ${k.lastName} enregistrée (format carré, allégée).`),
      error: e => this.fail(e),
    });
  }

  removePhoto(k: CandidateView): void {
    this.busy.set(true);
    this.api.deletePhoto(k.id).subscribe({ next: () => this.done('Photo retirée.'), error: e => this.fail(e) });
  }
}
