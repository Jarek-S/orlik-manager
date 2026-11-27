import { provideHttpClient, withFetch } from '@angular/common/http';
import {
  applicationConfig,
  componentWrapperDecorator,
  moduleMetadata,
  type Preview,
} from '@storybook/angular-vite';
import { LANGS, provideI18n } from '../src/app/core/i18n/i18n.providers';
import { StoryLanguage } from './language';

// The app always runs in the dark theme (index.html), so do the stories.
document.documentElement.classList.add('dark');

const preview: Preview = {
  decorators: [
    applicationConfig({ providers: [provideHttpClient(withFetch()), provideI18n()] }),
    moduleMetadata({ imports: [StoryLanguage] }),
    componentWrapperDecorator(StoryLanguage, ({ globals }) => ({ lang: globals['lang'] })),
  ],
  globalTypes: {
    lang: {
      description: 'Language of the UI texts',
      toolbar: { title: 'Language', icon: 'globe', items: [...LANGS], dynamicTitle: true },
    },
  },
  initialGlobals: { lang: 'pl' },
  parameters: {
    layout: 'centered',
    controls: {
      matchers: {
        color: /(background|color)$/i,
        date: /Date$/i,
      },
    },
  },
};

export default preview;
