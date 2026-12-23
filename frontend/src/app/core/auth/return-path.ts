import { inject } from '@angular/core';
import { type CanActivateFn, Router } from '@angular/router';
import { Session } from './session';

const STORAGE_KEY = 'orlik.return';
/** Long enough to register: the link from the verification e-mail may be opened hours later. */
const KEPT_FOR_MS = 24 * 60 * 60 * 1000;
const INVITATION = '/invite/';

/**
 * Where to go back after signing in: Keycloak always returns to the start page. In local, not session storage,
 * because the link from the verification e-mail opens in a new tab.
 */
export function rememberReturn(path: string): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ path, until: Date.now() + KEPT_FOR_MS }));
  } catch {
    // Storage switched off: signing in ends at the start page
  }
}

/** The remembered path of this app, if still valid. */
function remembered(): string | null {
  try {
    const { path, until } = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '{}');
    return typeof path === 'string' && /^\/[^/\\]/.test(path) && until > Date.now() ? path : null;
  } catch {
    return null;
  }
}

/**
 * On the start page: goes on to the remembered page, once. Somebody not signed in goes on only to an invitation —
 * after registering in a new tab they are signed in to Keycloak, but the app there does not know it yet; the
 * invitation's page asks them to sign in, which then takes one click.
 */
export const returnGuard: CanActivateFn = () => {
  const path = remembered();
  if (!path || !(inject(Session).signedIn() || path.startsWith(INVITATION))) {
    return true;
  }
  localStorage.removeItem(STORAGE_KEY);
  return inject(Router).parseUrl(path);
};
