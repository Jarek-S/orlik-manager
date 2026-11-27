import type { StorybookConfig } from '@storybook/angular-vite';

/**
 * Storybook (like a living component catalogue): every component on its own, with mocked data, no backend and no
 * sign-in. Stories live next to the components (`*.stories.ts`); `npm run storybook` → http://localhost:6006.
 */
const config: StorybookConfig = {
  stories: ['../src/**/*.mdx', '../src/**/*.stories.ts'],
  addons: ['@storybook/addon-a11y', '@storybook/addon-docs'],
  framework: '@storybook/angular-vite',
  // Translations (/i18n), the stadium images and the fonts the app serves from public/.
  staticDirs: ['../public'],
  core: { disableTelemetry: true },
};

export default config;
