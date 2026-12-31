import { ApolloLink, InMemoryCache } from '@apollo/client';
import type { Meta, StoryObj } from '@storybook/angular-vite';
import { provideRouter } from '@angular/router';
import { applicationConfig } from '@storybook/angular-vite';
import { provideApollo } from 'apollo-angular';
import { NEVER, Observable, of, throwError } from 'rxjs';
import { Session } from '../../core/auth/session';
import type { MeQuery } from '../../core/graphql/generated';
import { MyAccount } from './my-account';

/** Apollo answering every operation from `answer` instead of the backend. */
function apollo(answer: () => Observable<ApolloLink.Result>) {
  return applicationConfig({
    providers: [
      provideRouter([]),
      { provide: Session, useValue: { forget: () => undefined } },
      provideApollo(() => ({ link: new ApolloLink(answer), cache: new InMemoryCache() })),
    ],
  });
}

function me(overrides: Partial<MeQuery['me']> = {}): ApolloLink.Result {
  const data: MeQuery = {
    me: {
      __typename: 'Account',
      id: '0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90',
      email: 'anna@example.com',
      emailVerified: true,
      operator: false,
      ...overrides,
    },
  };
  return { data };
}

const meta: Meta<MyAccount> = {
  title: 'Features/MyAccount',
  component: MyAccount,
  // `account` is the component's internal resource, not an input.
  parameters: { layout: 'padded', controls: { exclude: ['account', 'deleted'] } },
};
export default meta;

type Story = StoryObj<MyAccount>;

export const Verified: Story = { decorators: [apollo(() => of(me()))] };

export const OperatorNotVerified: Story = {
  decorators: [apollo(() => of(me({ emailVerified: false, operator: true })))],
};

export const WithoutEmail: Story = { decorators: [apollo(() => of(me({ email: null })))] };

export const Loading: Story = { decorators: [apollo(() => NEVER)] };

export const AccessDenied: Story = {
  decorators: [
    apollo(() =>
      of({ errors: [{ message: 'Access denied', extensions: { code: 'ACCESS_DENIED' } }] }),
    ),
  ],
};

export const NoConnection: Story = {
  decorators: [apollo(() => throwError(() => new Error('Http failure response: 0 Unknown Error')))],
};
