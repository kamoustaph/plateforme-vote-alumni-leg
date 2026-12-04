import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** Photo du/de la candidat(e), ou ses initiales si la photo n'est pas encore disponible. */
@Component({
  selector: 'app-avatar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (src()) {
      <img class="avatar" [class.lg]="size() === 'lg'" [class.sm]="size() === 'sm'" [src]="src()"
           [alt]="'Photo de ' + firstName() + ' ' + lastName()" loading="lazy" decoding="async"
           [attr.width]="px()" [attr.height]="px()">
    } @else {
      <span class="avatar" [class.lg]="size() === 'lg'" [class.sm]="size() === 'sm'" aria-hidden="true">{{ initials() }}</span>
    }
  `,
})
export class Avatar {
  readonly src = input<string | null>(null);
  readonly firstName = input('');
  readonly lastName = input('');
  readonly size = input<'sm' | 'md' | 'lg'>('md');
  readonly px = computed(() => (this.size() === 'lg' ? 112 : this.size() === 'sm' ? 44 : 72));
  readonly initials = computed(() =>
    ((this.firstName()[0] ?? '') + (this.lastName()[0] ?? '')).toUpperCase());
}
