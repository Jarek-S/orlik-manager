import { CombinedGraphQLErrors, ServerError } from '@apollo/client/errors';
import type { Meta, StoryObj } from '@storybook/angular-vite';
import { ApiError } from './api-error';

function graphQlError(code: string, parameters?: Record<string, unknown>) {
  return new CombinedGraphQLErrors({
    errors: [{ message: code, extensions: { code, parameters } }],
  });
}

const meta: Meta<ApiError> = {
  title: 'Shared/ApiError',
  component: ApiError,
};
export default meta;

type Story = StoryObj<ApiError>;

export const AccessDenied: Story = { args: { error: graphQlError('ACCESS_DENIED') } };

export const ChangedMeanwhile: Story = {
  args: { error: graphQlError('CONCURRENT_MODIFICATION') },
};

export const SessionExpired: Story = {
  args: {
    error: new ServerError('Unauthorized', {
      response: new Response(null, { status: 401 }),
      bodyText: '',
    }),
  },
};

export const NoConnection: Story = {
  args: { error: new Error('Http failure response: 0 Unknown Error') },
};

/** A code the translations do not know yet: a general message instead of the key. */
export const UnknownCode: Story = { args: { error: graphQlError('BRAND_NEW_CODE') } };
