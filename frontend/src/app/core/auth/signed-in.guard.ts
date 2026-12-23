import { inject } from '@angular/core';
import { type CanActivateFn, Router } from '@angular/router';
import { rememberReturn } from './return-path';
import { Session } from './session';

/** Pages for signed-in users: anyone else goes to the start page, where they can sign in and come back. */
export const signedInGuard: CanActivateFn = (_route, state) => {
  if (inject(Session).signedIn()) {
    return true;
  }
  rememberReturn(state.url);
  return inject(Router).createUrlTree(['/']);
};
