import { inject } from '@angular/core';
import { type CanActivateFn, Router } from '@angular/router';
import { Session } from './session';

const STORAGE_KEY = 'orlik.return';
/** Long enough to register: the link from the verification e-mail may be opened hours later. */
const KEPT_FOR_MS = 24 * 60 * 60 * 1000;
const INVITATION = '/invite/';

/**
 * Once one tab has gone back, others still may for a moment: after registering, Keycloak finishes signing in both in
 * the tab from the e-mail and in the first one, at the same time.
 */
const KEPT_FOR_OTHER_TABS_MS = 60 * 1000;
/** In session storage: the shared path this tab has already gone back to. */
const USED_KEY = 'orlik.return.used';

interface Return {
  readonly path: string;
  readonly until: number;
}

/**
 * Where to go back after signing in: Keycloak always returns to the start page. Kept for this tab (session storage)
 * and, for the link from the verification e-mail, which opens in a new one, for all tabs (local storage).
 */
export function rememberReturn(path: string): void {
  const value: Return = { path, until: Date.now() + KEPT_FOR_MS };
  write(() => sessionStorage, value);
  write(() => localStorage, value);
}

/** The storage comes as a function: with storage switched off even reaching for it throws. */
function write(storage: () => Storage, value: Return): void {
  try {
    storage().setItem(STORAGE_KEY, JSON.stringify(value));
  } catch {
    // Storage switched off: signing in ends at the start page
  }
}

/** The remembered path of this app, if still valid. */
function read(storage: () => Storage): Return | null {
  try {
    const { path, until } = JSON.parse(storage().getItem(STORAGE_KEY) ?? '{}');
    return typeof path === 'string' && /^\/[^/\\]/.test(path) && until > Date.now()
      ? { path, until }
      : null;
  } catch {
    return null;
  }
}

/** This tab's own path, otherwise the shared one, unless this tab has already gone back to it. */
function remembered(): string | null {
  const own = read(() => sessionStorage);
  if (own) {
    return own.path;
  }
  const shared = read(() => localStorage);
  return shared && sessionStorage.getItem(USED_KEY) !== shared.path ? shared.path : null;
}

function markUsed(path: string): void {
  sessionStorage.removeItem(STORAGE_KEY);
  sessionStorage.setItem(USED_KEY, path);
  const shared = read(() => localStorage);
  if (shared?.path === path) {
    const until = Math.min(shared.until, Date.now() + KEPT_FOR_OTHER_TABS_MS);
    write(() => localStorage, { path, until });
  }
}

/**
 * On the start page: goes on to the remembered page, once in a tab. Somebody not signed in goes on only to an invitation —
 * after registering in a new tab they are signed in to Keycloak, but the app there does not know it yet; the
 * invitation's page asks them to sign in, which then takes one click.
 */
export const returnGuard: CanActivateFn = () => {
  const path = remembered();
  if (!path || !(inject(Session).signedIn() || path.startsWith(INVITATION))) {
    return true;
  }
  markUsed(path);
  return inject(Router).parseUrl(path);
};
