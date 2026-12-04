import { Routes } from '@angular/router';

import { adminGuard, voterGuard } from './core/guards';
import { HomePage } from './voter/home.page';

export const routes: Routes = [
  { path: '', component: HomePage, title: 'Vote — Réseau des Alumni du LEG' },
  {
    path: 'inscription',
    loadComponent: () => import('./voter/register.page').then(m => m.RegisterPage),
    title: 'Inscription — Vote',
  },
  {
    path: 'connexion',
    loadComponent: () => import('./voter/login.page').then(m => m.LoginPage),
    title: 'Identification — Vote',
  },
  {
    path: 'bulletin/:index',
    canActivate: [voterGuard],
    loadComponent: () => import('./voter/ballot.page').then(m => m.BallotPage),
    title: 'Bulletin — Vote',
  },
  {
    path: 'recapitulatif',
    canActivate: [voterGuard],
    loadComponent: () => import('./voter/recap.page').then(m => m.RecapPage),
    title: 'Récapitulatif — Vote',
  },
  {
    path: 'confirmation',
    loadComponent: () => import('./voter/done.page').then(m => m.DonePage),
    title: 'Vote enregistré',
  },
  // Espace des administrateurs : chargé uniquement à la demande (non téléchargé par les électeurs)
  {
    path: 'admin/connexion',
    loadComponent: () => import('./admin/admin-login.page').then(m => m.AdminLoginPage),
    title: 'Connexion administrateur',
  },
  {
    path: 'admin',
    canActivate: [adminGuard],
    loadChildren: () => import('./admin/admin.routes').then(m => m.ADMIN_ROUTES),
  },
  { path: '**', redirectTo: '' },
];
