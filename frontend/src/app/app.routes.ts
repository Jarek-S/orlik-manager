import { Routes } from '@angular/router';
import { returnGuard } from './core/auth/return-path';
import { signedInGuard } from './core/auth/signed-in.guard';
import { HomePage } from './features/home/home-page';

export const routes: Routes = [
  { path: '', pathMatch: 'full', component: HomePage, canActivate: [returnGuard] },
  {
    path: 'new',
    loadComponent: () =>
      import('./features/quick-list/create-quick-list').then((page) => page.CreateQuickList),
  },
  {
    path: 'm/:token',
    loadComponent: () =>
      import('./features/quick-list/quick-list-page').then((page) => page.QuickListPage),
  },
  {
    path: 'o/:token',
    loadComponent: () =>
      import('./features/quick-list/claim-quick-list').then((page) => page.ClaimQuickList),
  },
  {
    path: 's/:token',
    loadComponent: () =>
      import('./features/quick-list/claim-quick-list').then((page) => page.ClaimQuickList),
    data: { link: 'selector' },
  },
  {
    path: 'account',
    canActivate: [signedInGuard],
    loadComponent: () => import('./features/account/my-account').then((page) => page.MyAccount),
  },
  {
    path: 'groups/new',
    canActivate: [signedInGuard],
    loadComponent: () => import('./features/groups/create-group').then((page) => page.CreateGroup),
  },
  {
    path: 'groups/:id',
    canActivate: [signedInGuard],
    loadComponent: () => import('./features/groups/group-page').then((page) => page.GroupPage),
  },
  {
    path: 'groups/:id/matches',
    canActivate: [signedInGuard],
    loadComponent: () =>
      import('./features/matches/group-matches').then((page) => page.GroupMatches),
  },
  {
    path: 'groups/:id/scorers',
    canActivate: [signedInGuard],
    loadComponent: () =>
      import('./features/scorers/group-scorers').then((page) => page.GroupScorers),
  },
  {
    path: 'invite/:token',
    loadComponent: () =>
      import('./features/invitation/invitation-page').then((page) => page.InvitationPage),
  },
  {
    path: 'privacy',
    loadComponent: () => import('./features/legal/legal-pages').then((page) => page.PrivacyPolicy),
  },
  {
    path: 'terms',
    loadComponent: () => import('./features/legal/legal-pages').then((page) => page.Terms),
  },
  { path: '**', redirectTo: '' },
];
