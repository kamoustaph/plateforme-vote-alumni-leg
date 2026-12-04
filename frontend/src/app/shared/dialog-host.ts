import {
  ChangeDetectionStrategy, Component, ElementRef, computed, effect, inject, viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';

import { DialogService } from './dialog.service';

/**
 * Affiche la boîte de dialogue courante dans un élément <dialog> natif (modal accessible :
 * focus piégé, touche Échap, arrière-plan inerte) avec une animation d'ouverture.
 */
@Component({
  selector: 'app-dialog-host',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog #dlg [class]="'app-dialog tone-' + (d()?.tone ?? 'primary')"
            (cancel)="cancel($event)" (click)="backdrop($event)" aria-labelledby="dlg-title">
      @if (d(); as x) {
        <form class="dialog-body" (ngSubmit)="submit()">
          <div class="dialog-icon" aria-hidden="true">{{ x.icon ?? defaultIcon() }}</div>
          <h2 id="dlg-title">{{ x.title }}</h2>
          @if (x.message) { <p class="dialog-message">{{ x.message }}</p> }
          @if (x.details?.length) {
            <dl class="dialog-details">
              @for (it of x.details; track it.label) { <dt>{{ it.label }}</dt><dd>{{ it.value }}</dd> }
            </dl>
          }
          @for (f of x.fields ?? []; track f.key; let first = $first) {
            <div class="field">
              <label [for]="'dlg-' + f.key">{{ f.label }}</label>
              <input [id]="'dlg-' + f.key" [name]="f.key" [type]="f.type ?? 'text'" [(ngModel)]="values[f.key]"
                     [placeholder]="f.placeholder ?? ''" [attr.autocomplete]="f.autocomplete ?? 'off'"
                     [attr.data-autofocus]="first ? '' : null">
              @if (f.hint) { <p class="hint">{{ f.hint }}</p> }
            </div>
          }
          @if (x.checkbox) {
            <label class="checkbox mt"><input type="checkbox" name="dlg-check" [(ngModel)]="checked"> {{ x.checkbox.label }}</label>
          }
          @if (x.requireText) {
            <div class="field mt">
              <label for="dlg-require">Pour confirmer, saisissez <code>{{ x.requireText }}</code></label>
              <input id="dlg-require" name="dlg-require" type="text" [(ngModel)]="typed" autocomplete="off" data-autofocus>
            </div>
          }
          <div class="actions end dialog-actions">
            @if (x.cancelLabel !== null) {
              <button type="button" class="btn secondary" (click)="service.close(null)">{{ x.cancelLabel ?? 'Annuler' }}</button>
            }
            <button type="submit" class="btn" [class.danger]="x.tone === 'danger'" [class.success]="x.tone === 'success'"
                    [disabled]="!canSubmit()">{{ x.confirmLabel ?? 'Confirmer' }}</button>
          </div>
        </form>
      }
    </dialog>
  `,
})
export class DialogHost {
  readonly service = inject(DialogService);
  readonly d = this.service.current;
  private readonly dlg = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  values: Record<string, string> = {};
  checked = false;
  typed = '';

  readonly defaultIcon = computed(() => ({ danger: '⚠', success: '✓', primary: '?' })[this.d()?.tone ?? 'primary']);

  constructor() {
    effect(() => {
      const x = this.d();
      const el = this.dlg().nativeElement;
      if (x) {
        this.values = Object.fromEntries((x.fields ?? []).map(f => [f.key, f.value ?? '']));
        this.checked = !!x.checkbox?.checked;
        this.typed = '';
        if (!el.open) el.showModal();
        setTimeout(() => (el.querySelector('[data-autofocus]') as HTMLElement | null)?.focus(), 30);
      } else if (el.open) {
        el.classList.add('closing');
        setTimeout(() => { el.classList.remove('closing'); el.close(); }, 160);
      }
    });
  }

  canSubmit(): boolean {
    const x = this.d();
    if (!x) return false;
    if (x.requireText && this.typed !== x.requireText) return false;
    return (x.fields ?? []).every(f => !f.required || !!this.values[f.key]?.trim());
  }

  submit(): void {
    if (!this.canSubmit()) return;
    this.service.close({ values: { ...this.values }, checked: this.checked });
  }

  cancel(ev: Event): void {
    ev.preventDefault();
    this.service.close(null);
  }

  /** Clic sur l'arrière-plan : ferme, sauf pour les actions irréversibles. */
  backdrop(ev: MouseEvent): void {
    const x = this.d();
    if (ev.target === this.dlg().nativeElement && x && !x.requireText && x.tone !== 'danger') this.service.close(null);
  }
}
