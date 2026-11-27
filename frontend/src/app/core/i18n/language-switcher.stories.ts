import type { Meta, StoryObj } from '@storybook/angular-vite';
import { LanguageSwitcher } from './language-switcher';

const meta: Meta<LanguageSwitcher> = {
  title: 'Core/LanguageSwitcher',
  component: LanguageSwitcher,
};
export default meta;

/** Click a language: the switcher marks it (and in the app remembers it in this browser). */
export const Default: StoryObj<LanguageSwitcher> = {};
