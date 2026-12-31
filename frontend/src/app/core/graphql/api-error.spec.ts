import { CombinedGraphQLErrors, ServerError } from '@apollo/client/errors';
import { apiErrorCode } from './api-error';

describe('apiErrorCode', () => {
  function graphQlErrors(extensions?: Record<string, unknown>) {
    return new CombinedGraphQLErrors({ errors: [{ message: 'Failed', extensions }] });
  }

  function serverError(status: number, bodyText = '') {
    return new ServerError('Failed', { response: new Response(null, { status }), bodyText });
  }

  it('takes the code and parameters of the first GraphQL error', () => {
    expect(
      apiErrorCode(graphQlErrors({ code: 'TOO_MANY_PLAYERS', parameters: { max: 11 } })),
    ).toEqual({ code: 'TOO_MANY_PLAYERS', parameters: { max: 11 } });
  });

  it('treats a GraphQL error without a code as unknown', () => {
    expect(apiErrorCode(graphQlErrors())).toEqual({ code: 'UNKNOWN', parameters: {} });
  });

  it('asks to sign in again on HTTP 401', () => {
    expect(apiErrorCode(serverError(401)).code).toBe('UNAUTHENTICATED');
  });

  it('tells a deleted account apart from an expired session', () => {
    const body = '{"errors":[{"message":"x","extensions":{"code":"ACCOUNT_DELETED"}}]}';
    expect(apiErrorCode(serverError(401, body)).code).toBe('ACCOUNT_DELETED');
  });

  it('reports other HTTP failures and transport errors as no connection', () => {
    expect(apiErrorCode(serverError(502)).code).toBe('NETWORK');
    expect(apiErrorCode(new Error('Http failure response: 0 Unknown Error')).code).toBe('NETWORK');
  });
});
