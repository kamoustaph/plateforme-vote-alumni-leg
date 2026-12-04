import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { BallotContest } from '../core/models';
import { VoterSession } from '../core/voter-session.service';
import { BallotPage } from './ballot.page';

const CONTESTS: BallotContest[] = [
  { id: 1, title: 'Président(e)', sector: null, type: 'SINGLE_CANDIDATE',
    candidates: [{ id: 10, firstName: 'Mamadou', lastName: 'DIOUF', photoUrl: '/api/public/candidates/10/photo?v=1' }] },
  { id: 2, title: 'Vice-président(e) – Diaspora', sector: 'Diaspora', type: 'SINGLE_CANDIDATE',
    candidates: [{ id: 20, firstName: 'Cheikhouna', lastName: 'KA', photoUrl: null }] },
  { id: 7, title: 'Secrétaire général(e)', sector: null, type: 'MULTI_CANDIDATE', candidates: [
    { id: 70, firstName: 'Adama Mbagnick', lastName: 'NDOUR', photoUrl: null },
    { id: 71, firstName: 'Elhadji Diarga', lastName: 'DIOP', photoUrl: null },
    { id: 72, firstName: 'Samba', lastName: 'DIOUF', photoUrl: null },
  ] },
];

async function render(index: string) {
  const fixture = TestBed.createComponent(BallotPage);
  fixture.componentRef.setInput('index', index);
  await fixture.whenStable();
  return { fixture, el: fixture.nativeElement as HTMLElement };
}

describe('BallotPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      imports: [BallotPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const s = TestBed.inject(VoterSession);
    s.login('jeton', 'Awa');
    s.contests.set(CONTESTS);
  });

  it('poste à candidat(e) unique : photo, nom, et choix Pour / Contre / Neutre', async () => {
    const { fixture, el } = await render('1');
    expect(el.querySelector('h1')?.textContent).toContain('Président(e)');
    expect(el.textContent).toContain('Mamadou DIOUF');
    expect((el.querySelector('img.avatar') as HTMLImageElement).src).toContain('/api/public/candidates/10/photo');
    const radios = el.querySelectorAll<HTMLInputElement>('input[type=radio]');
    expect(Array.from(radios).map(r => r.value)).toEqual(['POUR', 'CONTRE', 'NEUTRE']);
    const next = Array.from(el.querySelectorAll('button')).find(b => b.textContent?.includes('Suivant'))!;
    expect(next.disabled).toBe(true);
    radios[2].click();
    await fixture.whenStable();
    expect(TestBed.inject(VoterSession).choiceFor(1)).toEqual({ contestId: 1, answer: 'NEUTRE' });
    expect(next.disabled).toBe(false);
  });

  it('affiche le bureau sectoriel des vice-présidences et les initiales sans photo', async () => {
    const { el } = await render('2');
    expect(el.textContent).toContain('Bureau sectoriel : Diaspora');
    expect(el.querySelector('span.avatar')?.textContent?.trim()).toBe('CK');
  });

  it('poste à plusieurs candidat(e)s : un(e) seul(e) choix possible, puis récapitulatif', async () => {
    const { fixture, el } = await render('3');
    expect(el.textContent).toContain('Bulletin 3 sur 3');
    const radios = el.querySelectorAll<HTMLInputElement>('input[type=radio]');
    expect(radios.length).toBe(3);
    expect(new Set(Array.from(radios).map(r => r.name)).size).toBe(1); // même groupe : choix unique
    radios[0].click();
    radios[1].click();
    await fixture.whenStable();
    expect(TestBed.inject(VoterSession).choiceFor(7)?.candidateId).toBe(71);
    expect(el.querySelectorAll('.option.selected').length).toBe(1);
    const router = TestBed.inject(Router);
    const nav = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    Array.from(el.querySelectorAll('button')).find(b => b.textContent?.includes('Récapitulatif'))!.click();
    expect(nav).toHaveBeenCalledWith(['/recapitulatif']);
  });
});
