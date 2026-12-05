import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    loadChildren: () => import('./features/transfers/transfers.routes').then((m) => m.TRANSFERS_ROUTES),
  },
  { path: '**', redirectTo: '' },
];
