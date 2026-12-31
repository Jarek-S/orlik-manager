import { computed, inject, Injectable } from '@angular/core';
import { Router } from '@angular/router';
import { TranslocoService } from '@jsverse/transloco';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { rememberReturn } from './return-path';

/** The signed-in user as the UI needs it, and signing in and out. */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly oidc = inject(OidcSecurityService);
  private readonly transloco = inject(TranslocoService);
  private readonly router = inject(Router);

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

  /** Goes to Keycloak's sign-in page, in the language of the app; afterwards back to the page open now. */
  signIn(): void {
    // The start page is where Keycloak returns anyway; a page refused by `signedInGuard` stays remembered
    if (this.router.url !== '/') {
      rememberReturn(this.router.url);
    }
    this.oidc.authorize(undefined, {
      customParams: { ui_locales: this.transloco.getActiveLang() },
    });
  }

  /**
   * Signs out in Keycloak too (revokes the refresh token) and comes back to the start page. When Keycloak refuses,
   * e.g. because the account was deleted on another device, at least here.
   */
  signOut(): void {
    this.oidc.logoffAndRevokeTokens().subscribe({
      error: () => {
        this.forget();
        void this.router.navigateByUrl('/');
      },
    });
  }

  /** Signs out only in this app: after deleting the account Keycloak has no session left to end. */
  forget(): void {
    this.oidc.logoffLocal();
  }
}
