import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { RegisterPage, looksLikeEmail } from './register.page';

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

describe('RegisterPage.valid', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('exige les quatre informations, une adresse plausible et la certification de membre', () => {
    const page = TestBed.createComponent(RegisterPage).componentInstance;
    expect(page.valid()).toBe(false);
    page.form = { firstName: 'Awa', lastName: 'NDIAYE', whatsapp: '77 123 45 67', email: 'awa@exemple.sn' };
    expect(page.valid()).toBe(false); // case « membre » non cochée
    page.member = true;
    expect(page.valid()).toBe(true);
    page.form.email = 'awa@exemple';
    expect(page.valid()).toBe(false);
    page.form = { firstName: 'Awa', lastName: ' ', whatsapp: '77 123 45 67', email: 'awa@exemple.sn' };
    expect(page.valid()).toBe(false);
    TestBed.inject(HttpTestingController).verify({ ignoreCancelled: true });
  });
});
