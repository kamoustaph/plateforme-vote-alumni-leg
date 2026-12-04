import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  AdminAccount, AuditEntry, BallotContest, CandidateView, Choice, ContestView, Dashboard, ElectionInfo,
  LoginResult, OtpRequestResult, OtpVerifyResult, Page, Participation, RegistrationInput, RegistrationResult,
  Results, VoterSort, VoterStatusFilter, VoterView,
} from './models';

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  // ------------------------------------------------------------------ Public / électeur
  election(): Observable<ElectionInfo> {
    return this.http.get<ElectionInfo>('/api/public/election');
  }

  /** Inscription en ligne : envoie un code de confirmation à l'adresse e-mail. */
  register(input: RegistrationInput): Observable<RegistrationResult> {
    return this.http.post<RegistrationResult>('/api/public/register', input);
  }

  requestCode(identifier: string): Observable<OtpRequestResult> {
    return this.http.post<OtpRequestResult>('/api/voter/otp/request', { identifier });
  }

  verifyCode(identifier: string, code: string): Observable<OtpVerifyResult> {
    return this.http.post<OtpVerifyResult>('/api/voter/otp/verify', { identifier, code });
  }

  ballot(): Observable<BallotContest[]> {
    return this.http.get<BallotContest[]>('/api/voter/ballot');
  }

  vote(choices: Choice[]): Observable<{ message: string }> {
    return this.http.post<{ message: string }>('/api/voter/vote', { choices });
  }

  // ------------------------------------------------------------------ Administrateurs
  login(username: string, password: string): Observable<LoginResult> {
    return this.http.post<LoginResult>('/api/admin/auth/login', { username, password });
  }

  dashboard(): Observable<Dashboard> {
    return this.http.get<Dashboard>('/api/admin/election');
  }

  participation(): Observable<Participation> {
    return this.http.get<Participation>('/api/admin/election/participation');
  }

  schedule(openingAt: string, closingAt: string): Observable<Dashboard> {
    return this.http.put<Dashboard>('/api/admin/election/schedule', { openingAt, closingAt });
  }

  unschedule(): Observable<Dashboard> {
    return this.http.delete<Dashboard>('/api/admin/election/schedule');
  }

  updateTitle(title: string): Observable<Dashboard> {
    return this.http.put<Dashboard>('/api/admin/election/title', { title });
  }

  setRegistrationOpen(open: boolean): Observable<Dashboard> {
    return this.http.put<Dashboard>('/api/admin/election/registration', { open });
  }

  closeNow(): Observable<Dashboard> {
    return this.http.post<Dashboard>('/api/admin/election/close', {});
  }

  reset(confirmation: string, deleteVoters: boolean): Observable<{ message: string }> {
    return this.http.post<{ message: string }>('/api/admin/election/reset', { confirmation, deleteVoters });
  }

  contests(): Observable<ContestView[]> {
    return this.http.get<ContestView[]>('/api/admin/contests');
  }

  createContest(title: string, sector: string | null): Observable<{ id: number }> {
    return this.http.post<{ id: number }>('/api/admin/contests', { title, sector });
  }

  updateContest(id: number, title: string, sector: string | null, displayOrder: number): Observable<{ id: number }> {
    return this.http.put<{ id: number }>(`/api/admin/contests/${id}`, { title, sector, displayOrder });
  }

  deleteContest(id: number): Observable<unknown> {
    return this.http.delete(`/api/admin/contests/${id}`);
  }

  createCandidate(contestId: number, firstName: string, lastName: string): Observable<CandidateView> {
    return this.http.post<CandidateView>(`/api/admin/contests/${contestId}/candidates`, { firstName, lastName });
  }

  updateCandidate(id: number, firstName: string, lastName: string, contestId: number): Observable<CandidateView> {
    return this.http.put<CandidateView>(`/api/admin/candidates/${id}`, { firstName, lastName, contestId });
  }

  deleteCandidate(id: number): Observable<unknown> {
    return this.http.delete(`/api/admin/candidates/${id}`);
  }

  uploadPhoto(id: number, file: Blob): Observable<CandidateView> {
    const form = new FormData();
    form.append('file', file, 'photo.jpg');
    return this.http.post<CandidateView>(`/api/admin/candidates/${id}/photo`, form);
  }

  deletePhoto(id: number): Observable<CandidateView> {
    return this.http.delete<CandidateView>(`/api/admin/candidates/${id}/photo`);
  }

  voters(q: string, status: VoterStatusFilter, sort: VoterSort, page: number, size = 25): Observable<Page<VoterView>> {
    const params = new HttpParams().set('q', q).set('status', status).set('sort', sort).set('page', page).set('size', size);
    return this.http.get<Page<VoterView>>('/api/admin/voters', { params });
  }

  updateVoter(id: number, v: Partial<VoterView>): Observable<VoterView> {
    return this.http.put<VoterView>(`/api/admin/voters/${id}`, v);
  }

  deleteVoter(id: number): Observable<unknown> {
    return this.http.delete(`/api/admin/voters/${id}`);
  }

  results(): Observable<Results> {
    return this.http.get<Results>('/api/admin/results');
  }

  /** Téléchargement authentifié d'un fichier (export, modèle). */
  download(url: string): Observable<Blob> {
    return this.http.get(url, { responseType: 'blob' });
  }

  audit(page: number, size = 25, action = '', q = ''): Observable<Page<AuditEntry>> {
    return this.http.get<Page<AuditEntry>>('/api/admin/audit', { params: { page, size, action, q } });
  }

  auditActions(): Observable<string[]> {
    return this.http.get<string[]>('/api/admin/audit/actions');
  }

  accounts(): Observable<AdminAccount[]> {
    return this.http.get<AdminAccount[]>('/api/admin/accounts');
  }

  createAccount(username: string, fullName: string, password: string): Observable<AdminAccount> {
    return this.http.post<AdminAccount>('/api/admin/accounts', { username, fullName, password });
  }

  setAccountActive(id: number, active: boolean): Observable<AdminAccount> {
    return this.http.put<AdminAccount>(`/api/admin/accounts/${id}/active`, { active });
  }

  resetAccountPassword(id: number, newPassword: string): Observable<unknown> {
    return this.http.put(`/api/admin/accounts/${id}/password`, { newPassword });
  }

  changeOwnPassword(currentPassword: string, newPassword: string): Observable<unknown> {
    return this.http.post('/api/admin/me/password', { currentPassword, newPassword });
  }
}

/** Déclenche le téléchargement d'un Blob dans le navigateur. */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

