/**
 * The service provider and data controller named in the terms and the privacy policy (all languages). The e-mail
 * address is kept in two parts and joined in the browser, so simple address harvesters do not find it in the page.
 */
export const LEGAL = {
  provider: 'Jarosław Spirydowicz',
  address: 'ul. Brzoskwiniowa 7, 72-010 Police',
  /** Shown only when set. */
  taxId: '9551425987',
  email: ['jarek', 'orlik.net.pl'] as const,
  /** Day the documents take effect, yyyy-mm-dd: set on the day they are published. */
  effectiveDate: '2026-12-04',
};
