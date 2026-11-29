import { Routes } from '@angular/router';
import { HomePage } from './features/home/home-page';

export const routes: Routes = [
  { path: '', component: HomePage },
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
  { path: '**', redirectTo: '' },
];
