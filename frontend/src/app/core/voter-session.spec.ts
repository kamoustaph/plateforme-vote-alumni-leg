import { TestBed } from '@angular/core/testing';

import { BallotContest } from './models';
import { VoterSession } from './voter-session.service';

const CONTESTS: BallotContest[] = [
  { id: 1, title: 'Président(e)', sector: null, type: 'SINGLE_CANDIDATE', candidates: [{ id: 10, firstName: 'Mamadou', lastName: 'DIOUF', photoUrl: null }] },
  { id: 7, title: 'Secrétaire général(e)', sector: null, type: 'MULTI_CANDIDATE', candidates: [
    { id: 70, firstName: 'Adama Mbagnick', lastName: 'NDOUR', photoUrl: null },
    { id: 71, firstName: 'Elhadji Diarga', lastName: 'DIOP', photoUrl: null },
  ] },
];

describe('VoterSession', () => {
  beforeEach(() => sessionStorage.clear());

  it('suit les choix, un seul par poste, et sait quand le bulletin est complet', () => {
    const s = TestBed.inject(VoterSession);
    s.login('jeton', 'Awa');
    s.contests.set(CONTESTS);
    expect(s.complete()).toBe(false);
    s.choose(1, { answer: 'POUR' });
    s.choose(7, { candidateId: 70 });
    s.choose(7, { candidateId: 71 }); // correction : remplace le choix précédent
    expect(s.answeredCount()).toBe(2);
    expect(s.complete()).toBe(true);
    expect(s.orderedChoices()).toEqual([
      { contestId: 1, answer: 'POUR' },
      { contestId: 7, candidateId: 71 },
    ]);
  });

  it('efface jeton et choix à la déconnexion / après validation', () => {
    const s = TestBed.inject(VoterSession);
    s.login('jeton', 'Awa');
    s.choose(1, { answer: 'CONTRE' });
    s.clear();
    expect(s.token()).toBeNull();
    expect(s.choices()).toEqual({});
    expect(sessionStorage.getItem('vote.voter.choices')).toBeNull();
    expect(sessionStorage.getItem('vote.voter.token')).toBeNull();
  });
});
