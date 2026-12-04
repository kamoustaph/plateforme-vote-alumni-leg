import { Routes } from '@angular/router';

import { AdminLayout } from './admin-layout';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayout,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'tableau-de-bord' },
      { path: 'tableau-de-bord', loadComponent: () => import('./dashboard.page').then(m => m.DashboardPage), title: 'Tableau de bord' },
      { path: 'candidats', loadComponent: () => import('./candidates.page').then(m => m.CandidatesPage), title: 'Candidat(e)s' },
      { path: 'inscrits', loadComponent: () => import('./voters.page').then(m => m.VotersPage), title: 'Inscrits' },
      { path: 'liste-electorale', redirectTo: 'inscrits' },
      { path: 'resultats', loadComponent: () => import('./results.page').then(m => m.ResultsPage), title: 'Résultats' },
      { path: 'journal', loadComponent: () => import('./audit.page').then(m => m.AuditPage), title: 'Journal des actions' },
      { path: 'comptes', loadComponent: () => import('./accounts.page').then(m => m.AccountsPage), title: 'Comptes administrateurs' },
    ],
  },
];
