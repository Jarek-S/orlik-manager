import { CombinedGraphQLErrors, ServerError } from '@apollo/client/errors';

/**
 * Codes the frontend sets itself, when the failure never reached the API's error handling. They live next to the
 * API's codes (`extensions.code`, `common.CommonErrorCode` and the modules' enums in the backend) under
 * `errors.<code>` in the translations, so the backend must not use these names for anything else. The backend's
 * `UNAUTHENTICATED` (a field that needs signing in, request without a token) is the same case as HTTP 401 here.
 */
export const CLIENT_ERROR_CODES = ['UNAUTHENTICATED', 'NETWORK', 'UNKNOWN'] as const;

/** What to tell the user about a failed API call: a code and the values for its translated message. */
export interface ApiErrorCode {
  readonly code: string;
  readonly parameters: Record<string, unknown>;
}

/**
 * The code of a failed Apollo operation: the first GraphQL error's `extensions.code` (with
 * `extensions.parameters`), `UNAUTHENTICATED` for HTTP 401 (token missing or expired; `ACCOUNT_DELETED` when its body says so), `NETWORK` when the API
 * cannot be reached or answers with a server error page.
 */
export function apiErrorCode(error: unknown): ApiErrorCode {
  if (CombinedGraphQLErrors.is(error)) {
    const extensions = error.errors[0]?.extensions;
    const code = extensions?.['code'];
    const parameters = extensions?.['parameters'];
    return {
      code: typeof code === 'string' ? code : 'UNKNOWN',
      parameters: isRecord(parameters) ? parameters : {},
    };
  }
  if (ServerError.is(error)) {
    if (error.statusCode !== 401) {
      return { code: 'NETWORK', parameters: {} };
    }
    // The one 401 with a code of its own: signing in again does not help
    const deleted = error.bodyText.includes('"ACCOUNT_DELETED"');
    return { code: deleted ? 'ACCOUNT_DELETED' : 'UNAUTHENTICATED', parameters: {} };
  }
  return { code: 'NETWORK', parameters: {} };
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}
