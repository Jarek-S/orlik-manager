import type { Provider } from '@angular/core';
import { TURNSTILE, type Turnstile } from './turnstile';

/** Token the stand-in widget hands out (the backend's test check accepts any token). */
export const TEST_HUMAN_CHECK_TOKEN = 'test-human';

/** For tests and Storybook: a Turnstile that passes at once, without Cloudflare. */
export function provideFakeTurnstile(): Provider {
  let pass: (() => void) | undefined;
  const turnstile: Turnstile = {
    render: (container, options) => {
      container.textContent = '✓';
      pass = () => queueMicrotask(() => options.callback(TEST_HUMAN_CHECK_TOKEN));
      pass();
      return 'fake-widget';
    },
    reset: () => pass?.(),
    remove: () => undefined,
  };
  return { provide: TURNSTILE, useValue: () => Promise.resolve(turnstile) };
}
