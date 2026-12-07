import { DOCUMENT, inject, InjectionToken } from '@angular/core';

/** The part of Cloudflare's Turnstile API the app uses (https://developers.cloudflare.com/turnstile/). */
export interface Turnstile {
  render(container: HTMLElement, options: TurnstileOptions): string;
  reset(widgetId: string): void;
  remove(widgetId: string): void;
}

export interface TurnstileOptions {
  sitekey: string;
  language: string;
  theme: 'dark' | 'light' | 'auto';
  /** `interaction-only`: invisible unless Cloudflare needs a click from the person. */
  appearance: 'always' | 'execute' | 'interaction-only';
  /** `flexible`: as wide as its container (at least 300 px). */
  size: 'normal' | 'flexible' | 'compact';
  callback: (token: string) => void;
  'before-interactive-callback': () => void;
  'after-interactive-callback': () => void;
  'expired-callback': () => void;
  'error-callback': () => void;
}

const SCRIPT = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';

/**
 * Loads Turnstile from Cloudflare once per page. Tests and Storybook provide a stand-in instead, so they need no
 * network.
 */
export const TURNSTILE = new InjectionToken<() => Promise<Turnstile>>('Turnstile loader', {
  providedIn: 'root',
  factory: () => {
    const document = inject(DOCUMENT);
    let loading: Promise<Turnstile> | undefined;
    return () =>
      (loading ??= new Promise<Turnstile>((resolve, reject) => {
        const script = document.createElement('script');
        script.src = SCRIPT;
        script.async = true;
        script.onload = () => {
          const turnstile = (document.defaultView as { turnstile?: Turnstile } | null)?.turnstile;
          if (turnstile) {
            resolve(turnstile);
          } else {
            reject(new Error('Turnstile did not load'));
          }
        };
        script.onerror = () => {
          loading = undefined;
          reject(new Error('Turnstile could not be loaded'));
        };
        document.head.appendChild(script);
      }));
  },
});
