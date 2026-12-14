/** The public link players get: `/m/<token>`. */
export function playerLink(origin: string, token: string): string {
  return `${origin}/m/${token}`;
}

/** The secret organizer link: `/o/<token>` — opening it makes the browser an organizer of the list. */
export function organizerLink(origin: string, organizerToken: string): string {
  return `${origin}/o/${organizerToken}`;
}

/** The selector link: `/s/<token>` — opening it lets the browser pick the teams of the list's current date. */
export function selectorLink(origin: string, selectorToken: string): string {
  return `${origin}/s/${selectorToken}`;
}

/**
 * Opens the CoachPad notebook on an Android phone to import the published teams (`coachpad://import?list=<token>`),
 * as an intent address: only that app (package `eu.coachpad`) takes it, and without it the browser opens its
 * Google Play page.
 */
export function coachPadLink(token: string): string {
  const play = encodeURIComponent('https://play.google.com/store/apps/details?id=eu.coachpad');
  return `intent://import?list=${token}#Intent;scheme=coachpad;package=eu.coachpad;S.browser_fallback_url=${play};end`;
}
