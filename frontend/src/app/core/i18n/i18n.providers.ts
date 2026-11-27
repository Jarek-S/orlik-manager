import {
  EnvironmentProviders,
  inject,
  isDevMode,
  makeEnvironmentProviders,
  provideAppInitializer,
} from '@angular/core';
import { getBrowserLang, provideTransloco, TranslocoService } from '@jsverse/transloco';
import { firstValueFrom } from 'rxjs';
import { TranslocoHttpLoader } from './transloco-http-loader';

export const LANGS = ['pl', 'en', 'de'] as const;
export type Lang = (typeof LANGS)[number];
export const DEFAULT_LANG: Lang = 'pl';

/** The browser's language if the platform supports it, otherwise Polish. */
export function detectLang(browserLang: string | undefined): Lang {
  return LANGS.find((lang) => lang === browserLang) ?? DEFAULT_LANG;
}

/**
 * Transloco with PL / EN / DE; the starting language follows the browser. The translations of the starting
 * language are loaded before the first render, so no untranslated keys flash on screen.
 */
export function provideI18n(): EnvironmentProviders {
  return makeEnvironmentProviders([
    provideTransloco({
      config: {
        availableLangs: [...LANGS],
        defaultLang: DEFAULT_LANG,
        fallbackLang: DEFAULT_LANG,
        reRenderOnLangChange: true,
        prodMode: !isDevMode(),
        missingHandler: { useFallbackTranslation: true },
      },
      loader: TranslocoHttpLoader,
    }),
    provideAppInitializer(() => {
      const transloco = inject(TranslocoService);
      const lang = detectLang(getBrowserLang());
      transloco.setActiveLang(lang);
      return firstValueFrom(transloco.load(lang));
    }),
  ]);
}
