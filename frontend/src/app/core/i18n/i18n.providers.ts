import {
  DOCUMENT,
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
/** `localStorage` key of the language the user picked in the switcher. */
export const LANG_STORAGE_KEY = 'orlik.lang';

/** The language the user picked before, else the browser's if the platform speaks it, else Polish. */
export function detectLang(storedLang: string | null, browserLang: string | undefined): Lang {
  return (
    LANGS.find((lang) => lang === storedLang) ??
    LANGS.find((lang) => lang === browserLang) ??
    DEFAULT_LANG
  );
}

function storedLang(): string | null {
  try {
    return localStorage.getItem(LANG_STORAGE_KEY);
  } catch {
    return null;
  }
}

/**
 * Transloco with PL / EN / DE; the starting language is the user's earlier choice or the browser's. The translations of the starting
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
      const lang = detectLang(storedLang(), getBrowserLang());
      transloco.setActiveLang(lang);
      inject(DOCUMENT).documentElement.lang = lang;
      return firstValueFrom(transloco.load(lang));
    }),
  ]);
}
