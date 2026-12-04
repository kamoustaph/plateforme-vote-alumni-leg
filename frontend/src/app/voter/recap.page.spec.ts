import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { BallotContest } from '../core/models';
import { VoterSession } from '../core/voter-session.service';
import { DialogService } from '../shared/dialog.service';
import { RecapPage } from './recap.page';

const CONTESTS: BallotContest[] = [
  { id: 1, title: 'Président(e)', sector: null, type: 'SINGLE_CANDIDATE',
    candidates: [{ id: 10, firstName: 'Mamadou', lastName: 'DIOUF', photoUrl: null }] },
  { id: 7, title: 'Secrétaire général(e)', sector: null, type: 'MULTI_CANDIDATE', candidates: [
    { id: 70, firstName: 'Adama Mbagnick', lastName: 'NDOUR', photoUrl: null },
    { id: 71, firstName: 'Elhadji Diarga', lastName: 'DIOP', photoUrl: null },
  ] },
];

describe('RecapPage', () => {
  let session: VoterSession;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      imports: [RecapPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    session = TestBed.inject(VoterSession);
    session.login('jeton', 'Awa');
    session.contests.set(CONTESTS);
  });

  it('bloque la validation tant que tous les postes ne sont pas remplis', async () => {
    session.choose(1, { answer: 'POUR' });
    const fixture = TestBed.createComponent(RecapPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Aucun choix');
    expect(el.textContent).toContain('Faites un choix pour chacun des 2 postes');
    expect(Array.from(el.querySelectorAll('button')).some(b => b.textContent?.includes('Valider'))).toBe(false);
    expect(el.querySelectorAll('a.btn').length).toBe(2); // un lien « Modifier » par poste
  });

  it('résume les choix, demande confirmation, envoie puis efface la session', async () => {
    session.choose(1, { answer: 'CONTRE' });
    session.choose(7, { candidateId: 71 });
    const fixture = TestBed.createComponent(RecapPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Contre');
    expect(el.textContent).toContain('Elhadji Diarga DIOP');

    const btn = (label: string) => Array.from(el.querySelectorAll('button')).find(b => b.textContent?.includes(label))!;
    const dialog = TestBed.inject(DialogService);
    btn('Valider définitivement').click();
    await fixture.whenStable();
    expect(dialog.current()?.message).toContain('plus aucune modification ne sera possible');
    expect(dialog.current()?.confirmLabel).toBe('Oui, envoyer mon vote');

    // « Revenir » : rien n'est envoyé
    dialog.close(null);
    await fixture.whenStable();
    TestBed.inject(HttpTestingController).expectNone('/api/voter/vote');

    const nav = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    btn('Valider définitivement').click();
    await fixture.whenStable();
    dialog.close({ values: {}, checked: false });
    await new Promise(r => setTimeout(r)); // reprise après la boîte de dialogue
    const req = TestBed.inject(HttpTestingController).expectOne('/api/voter/vote');
    expect(req.request.body).toEqual({ choices: [{ contestId: 1, answer: 'CONTRE' }, { contestId: 7, candidateId: 71 }] });
    req.flush({ message: 'Votre vote a bien été enregistré.' });
    expect(nav).toHaveBeenCalledWith(['/confirmation'], { replaceUrl: true });
    expect(session.token()).toBeNull();
    expect(session.choices()).toEqual({});
  });

  it('électeur ayant déjà voté : redirigé vers la confirmation', async () => {
    session.choose(1, { answer: 'POUR' });
    session.choose(7, { candidateId: 70 });
    const fixture = TestBed.createComponent(RecapPage);
    await fixture.whenStable();
    fixture.componentInstance.submit();
    const nav = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpTestingController).expectOne('/api/voter/vote')
      .flush({ code: 'ALREADY_VOTED', message: 'Vous avez déjà voté.' }, { status: 409, statusText: 'Conflict' });
    expect(nav).toHaveBeenCalledWith(['/confirmation'], { queryParams: { deja: 1 }, replaceUrl: true });
  });
});
