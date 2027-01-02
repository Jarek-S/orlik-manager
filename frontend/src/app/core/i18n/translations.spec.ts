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
    const backend = [
      // common.CommonErrorCode
      'INVALID_REQUEST',
      'INVALID_INPUT',
      'QUERY_TOO_COMPLEX',
      'NOT_FOUND',
      'UNAUTHENTICATED',
      'ACCESS_DENIED',
      'CONCURRENT_MODIFICATION',
      'HUMAN_CHECK_FAILED',
      'TOO_MANY_REQUESTS',
      'INTERNAL_ERROR',
      // account.AccountErrorCode
      'ACCOUNT_DELETED',
      // match.MatchErrorCode
      'SIGNUPS_CLOSED',
      'MATCH_STARTED',
      'MATCH_NOT_STARTED',
      'MATCH_CANCELLED',
      'MATCH_HAS_SIGNUPS',
      'GOAL_LIMIT',
      'PLAYER_HAS_GOALS',
      'TOO_FEW_PLACES',
      'MATCH_LIMIT',
      'BROWSER_SIGNUP_LIMIT',
      'NAME_TAKEN',
      'SIGNUPS_OPEN',
      'NOT_ON_THE_LIST',
      'MATCH_DATE_OUT_OF_RANGE',
      'NO_SELECTOR',
      // quicklist.QuickListErrorCode
      'QUICK_LIST_EXPIRED',
      'ORGANIZER_LINK_INVALID',
      'SELECTOR_LINK_INVALID',
      // group.GroupErrorCode
      'GROUP_FULL',
      'PLAYER_HAS_ACCOUNT',
      'OWNER_CANNOT_LEAVE',
      'OWNS_GROUP',
      'PLAYER_WITHOUT_ACCOUNT',
      'NOT_AN_ADMIN',
      'GROUP_CLOSED',
      'GROUP_NOT_CLOSED',
      'ALREADY_IN_GROUP',
      // pitch.PitchErrorCode
      'PITCH_LIMIT',
      // invitation.InvitationErrorCode
      'INVITATION_INVALID',
    ];

    // UNAUTHENTICATED is both: the backend's code for a field that needs signing in, the frontend's for HTTP 401
    expect(Object.keys(pl.errors).sort()).toEqual(
      [...new Set([...backend, ...CLIENT_ERROR_CODES])].sort(),
    );
  });
});
