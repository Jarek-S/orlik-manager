import de from '../../../../public/i18n/de.json';
import en from '../../../../public/i18n/en.json';
import pl from '../../../../public/i18n/pl.json';
import { CLIENT_ERROR_CODES } from '../graphql/api-error';

/** Every text exists in every language: a key missing in one file would show Polish (the fallback) there. */
describe('translations', () => {
  function keys(translation: object, prefix = ''): string[] {
    return Object.entries(translation).flatMap(([key, value]) =>
      typeof value === 'object' && value !== null
        ? keys(value as object, `${prefix}${key}.`)
        : [`${prefix}${key}`],
    );
  }

  it('have the same keys in PL, EN and DE', () => {
    const polish = keys(pl).sort();

    expect(keys(en).sort()).toEqual(polish);
    expect(keys(de).sort()).toEqual(polish);
  });

  it('translate the API error codes the backend knows and the ones the frontend sets', () => {
    expect(Object.keys(pl.errors).sort()).toEqual(
      [
        // backend: common.CommonErrorCode
        'INVALID_REQUEST',
        'INVALID_INPUT',
        'QUERY_TOO_COMPLEX',
        'NOT_FOUND',
        'ACCESS_DENIED',
        'CONCURRENT_MODIFICATION',
        'INTERNAL_ERROR',
        ...CLIENT_ERROR_CODES,
      ].sort(),
    );
  });
});
