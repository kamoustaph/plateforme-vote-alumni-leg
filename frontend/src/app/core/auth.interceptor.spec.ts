import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { AdminSession } from './admin-session.service';
import { authInterceptor } from './auth.interceptor';
import { VoterSession } from './voter-session.service';

describe('authInterceptor', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(AdminSession).login({ token: 'ADM', username: 'admin', fullName: 'A' });
    TestBed.inject(VoterSession).login('VOT', 'Awa');
  });

  it('envoie le jeton administrateur uniquement aux routes administrateur', () => {
    http.get('/api/admin/voters').subscribe();
    expect(ctrl.expectOne('/api/admin/voters').request.headers.get('Authorization')).toBe('Bearer ADM');
    http.post('/api/admin/auth/login', {}).subscribe();
    expect(ctrl.expectOne('/api/admin/auth/login').request.headers.has('Authorization')).toBe(false);
  });

  it("envoie le jeton électeur au bulletin, jamais à l'API publique", () => {
    http.get('/api/voter/ballot').subscribe();
    expect(ctrl.expectOne('/api/voter/ballot').request.headers.get('Authorization')).toBe('Bearer VOT');
    http.get('/api/public/election').subscribe();
    expect(ctrl.expectOne('/api/public/election').request.headers.has('Authorization')).toBe(false);
  });

  it('déconnecte et redirige quand la session électeur a expiré', () => {
    const router = TestBed.inject(Router);
    const nav = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    http.get('/api/voter/ballot').subscribe({ error: () => undefined });
    ctrl.expectOne('/api/voter/ballot').flush({ code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });
    expect(TestBed.inject(VoterSession).token()).toBeNull();
    expect(nav).toHaveBeenCalledWith(['/connexion'], { queryParams: { expire: 1 } });
  });
});
