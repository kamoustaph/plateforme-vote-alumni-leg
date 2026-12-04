import { TestBed } from '@angular/core/testing';

import { Countdown } from './countdown';

describe('Countdown', () => {
  afterEach(() => vi.useRealTimers());

  it('affiche le temps restant puis prévient quand l\'heure d\'ouverture est atteinte', () => {
    vi.useFakeTimers();
    const fixture = TestBed.createComponent(Countdown);
    fixture.componentRef.setInput('target', new Date(Date.now() + 3000).toISOString());
    let reached = 0;
    fixture.componentInstance.reached.subscribe(() => reached++);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('03');
    vi.advanceTimersByTime(4000);
    TestBed.tick();
    expect(reached).toBe(0); // marge de 2 s après l'heure atteinte
    vi.advanceTimersByTime(2500);
    expect(reached).toBe(1);
    vi.advanceTimersByTime(10000);
    expect(reached).toBe(1); // une seule fois
  });
});
