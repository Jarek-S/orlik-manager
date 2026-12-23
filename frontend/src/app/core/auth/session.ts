import { computed, inject, Injectable } from '@angular/core';
import { TranslocoService } from '@jsverse/transloco';
import { OidcSecurityService } from 'angular-auth-oidc-client';

/** The signed-in user as the UI needs it, and signing in and out. */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly oidc = inject(OidcSecurityService);
  private readonly transloco = inject(TranslocoService);

  readonly signedIn = computed(() => this.oidc.authenticated().isAuthenticated);

  private readonly user = computed(
    () => this.oidc.userData().userData as { given_name?: string; email?: string } | null,
  );

  /** First name from the identity provider. */
  readonly firstName = computed<string | null>(() => this.user()?.given_name ?? null);

  /** First name, otherwise the e-mail address. */
  readonly displayName = computed<string | null>(
    () => this.firstName() ?? this.user()?.email ?? null,
  );

  /** Goes to Keycloak's sign-in page, in the language of the app. */
  signIn(): void {
    this.oidc.authorize(undefined, {
      customParams: { ui_locales: this.transloco.getActiveLang() },
    });
  }

  /** Signs out in Keycloak too (revokes the refresh token) and comes back to the start page. */
  signOut(): void {
    this.oidc.logoffAndRevokeTokens().subscribe();
  }
}
