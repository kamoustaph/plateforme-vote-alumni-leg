import { looksLikeEmail } from './register.page';

describe('looksLikeEmail', () => {
  it('accepte les adresses usuelles', () => {
    for (const ok of ['awa@exemple.sn', ' moussa.fall@gmail.com ', 'a.b+vote@sous.domaine.org']) {
      expect(looksLikeEmail(ok)).toBe(true);
    }
  });

  it('refuse les saisies incomplètes ou malformées', () => {
    for (const ko of ['', 'awa', 'awa@', '@exemple.sn', 'awa@exemple', 'awa@exemple.', 'a@b@c.sn', 'awa @exemple.sn', 'awa@.sn']) {
      expect(looksLikeEmail(ko)).toBe(false);
    }
  });

  it('reste rapide sur une très longue saisie (pas de retour arrière)', () => {
    const t = performance.now();
    looksLikeEmail('a'.repeat(50_000) + '@' + '.'.repeat(50_000));
    expect(performance.now() - t).toBeLessThan(200);
  });
});
