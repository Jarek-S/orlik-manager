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
