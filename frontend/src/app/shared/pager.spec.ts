import { TestBed } from '@angular/core/testing';

import { Pager, pageItems } from './pager';

describe('Pager', () => {
  it('numérote toutes les pages quand il y en a peu', () => {
    expect(pageItems(0, 5)).toEqual([0, 1, 2, 3, 4]);
  });

  it('abrège avec des ellipses autour de la page courante', () => {
    expect(pageItems(0, 20)).toEqual([0, 1, 2, 3, -1, 19]);
    expect(pageItems(10, 20)).toEqual([0, -1, 9, 10, 11, -1, 19]);
    expect(pageItems(19, 20)).toEqual([0, -1, 16, 17, 18, 19]);
  });

  it('affiche la plage et émet la page choisie', async () => {
    const fixture = TestBed.createComponent(Pager);
    fixture.componentRef.setInput('page', 1);
    fixture.componentRef.setInput('size', 25);
    fixture.componentRef.setInput('total', 312);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('26–50 sur 312');
    const emitted: number[] = [];
    fixture.componentInstance.pageChange.subscribe(p => emitted.push(p));
    (el.querySelector('[aria-label="Page suivante"]') as HTMLButtonElement).click();
    Array.from(el.querySelectorAll('button')).find(b => b.textContent?.trim() === '13')!.click();
    expect(emitted).toEqual([2, 12]);
  });
});
