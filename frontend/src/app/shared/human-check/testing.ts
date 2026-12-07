import type { Provider } from '@angular/core';
import { TURNSTILE, type Turnstile, type TurnstileOptions } from './turnstile';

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

/**
 * For tests of the waiting form: a Turnstile that passes only when the test says so, and may first ask for a
 * click (the widget of `interaction-only` showing up).
 */
export function controlledFakeTurnstile() {
  let options: TurnstileOptions | undefined;
  const turnstile: Turnstile = {
    render: (_container, renderOptions) => {
      options = renderOptions;
      return 'fake-widget';
    },
    reset: () => undefined,
    remove: () => undefined,
  };
  return {
    provider: { provide: TURNSTILE, useValue: () => Promise.resolve(turnstile) } satisfies Provider,
    askForClick: () => options?.['before-interactive-callback'](),
    pass: () => {
      options?.['after-interactive-callback']();
      options?.callback(TEST_HUMAN_CHECK_TOKEN);
    },
  };
}
