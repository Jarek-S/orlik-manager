import { inject } from '@angular/core';
import { type CanActivateFn, Router } from '@angular/router';
import { Session } from './session';

/** Pages for signed-in users: anyone else goes to the start page, where they can sign in. */
export const signedInGuard: CanActivateFn = () =>
  inject(Session).signedIn() || inject(Router).createUrlTree(['/']);
