import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';

/**
 * Pagination numérotée : « ‹ 1 … 4 5 6 … 20 › », avec le rappel « 26–50 sur 312 ».
 * Les pages sont numérotées à partir de 0 côté serveur, de 1 à l'affichage.
 */
@Component({
  selector: 'app-pager',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="pager" aria-label="Pagination">
      <span class="small muted">{{ range() }}</span>
      @if (pageCount() > 1) {
        <div class="pager-buttons">
          <button type="button" class="pg" [disabled]="page() === 0" (click)="go(page() - 1)" aria-label="Page précédente">‹</button>
          @for (p of items(); track $index) {
            @if (p === -1) {
              <span class="pg-gap" aria-hidden="true">…</span>
            } @else {
              <button type="button" class="pg" [class.current]="p === page()" [attr.aria-current]="p === page() ? 'page' : null"
                      (click)="go(p)">{{ p + 1 }}</button>
            }
          }
          <button type="button" class="pg" [disabled]="page() + 1 >= pageCount()" (click)="go(page() + 1)" aria-label="Page suivante">›</button>
        </div>
      }
    </nav>
  `,
})
export class Pager {
  readonly page = input.required<number>();
  readonly size = input.required<number>();
  readonly total = input.required<number>();
  readonly pageChange = output<number>();

  readonly pageCount = computed(() => Math.max(1, Math.ceil(this.total() / this.size())));

  readonly range = computed(() => {
    const t = this.total();
    if (t === 0) return 'Aucun élément';
    const from = this.page() * this.size() + 1;
    const to = Math.min(t, from + this.size() - 1);
    return `${from}–${to} sur ${t.toLocaleString('fr-FR')}`;
  });

  /** Pages à afficher (-1 = ellipse). */
  readonly items = computed(() => pageItems(this.page(), this.pageCount()));

  go(p: number): void {
    if (p >= 0 && p < this.pageCount() && p !== this.page()) this.pageChange.emit(p);
  }
}

export function pageItems(current: number, count: number): number[] {
  if (count <= 7) return Array.from({ length: count }, (_, i) => i);
  const set = new Set([0, count - 1, current - 1, current, current + 1].filter(p => p >= 0 && p < count));
  if (current <= 2) [1, 2, 3].forEach(p => set.add(p));
  if (current >= count - 3) [count - 4, count - 3, count - 2].forEach(p => set.add(p));
  const sorted = [...set].sort((a, b) => a - b);
  const out: number[] = [];
  sorted.forEach((p, i) => {
    if (i > 0 && p - sorted[i - 1] > 1) out.push(-1);
    out.push(p);
  });
  return out;
}
