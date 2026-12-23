import {
  afterRenderEffect,
  Component,
  computed,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  type OnInit,
  output,
  signal,
} from '@angular/core';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import {
  type GroupInvitationsQuery,
  InvitePlayerDocument,
  RevokeInvitationDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import type { GroupPlayer } from './player-form';

export type Invitation = GroupInvitationsQuery['groupInvitations'][number];

export function expired(invitation: Invitation): boolean {
  return Date.parse(invitation.expiresAt) <= Date.now();
}

/**
 * For whoever runs the group: the personal link with which a player without an account joins. Opening it creates the
 * link at once, unless one already waits to be used: that one cannot be shown again, only replaced or taken back.
 */
@Component({
  selector: 'app-player-invitation',
  imports: [TranslocoDirective, HlmButton, ApiError, CopyLink],
  host: { class: 'block', '(keydown.escape)': 'closed.emit()' },
  template: `
    <section
      *transloco="let t; prefix: 'groups.invitation'"
      class="flex flex-col gap-3 rounded-md border border-white/15 bg-white/5 p-3"
      [attr.aria-label]="t('title', { name: player().displayName })"
    >
      <p class="font-medium wrap-break-word">{{ t('title', { name: player().displayName }) }}</p>
      <div class="flex flex-col gap-3 empty:hidden" aria-live="polite">
        @if (link(); as link) {
          <app-copy-link
            [url]="link"
            [label]="t('copy')"
            [shareLabel]="t('share')"
            [shareTitle]="t('shareTitle', { group: groupName() })"
          />
          <p class="text-sm text-muted-foreground">{{ t('linkHint', { until: until() }) }}</p>
        } @else if (invitation()) {
          <p class="text-sm">{{ t('waiting', { until: until() }) }}</p>
        }
      </div>
      @if (error()) {
        <app-api-error [error]="error()" />
      }
      <div class="flex flex-wrap items-center gap-2">
        @if (!link()) {
          <button hlmBtn size="sm" type="button" [disabled]="busy()" (click)="invite()">
            {{ busy() ? t('creating') : t('newLink') }}
          </button>
        }
        <button hlmBtn variant="ghost" size="sm" type="button" (click)="closed.emit()">
          {{ t('close') }}
        </button>
        @if (invitation()) {
          <button
            hlmBtn
            variant="ghost"
            size="sm"
            type="button"
            class="ml-auto text-destructive"
            [disabled]="busy()"
            (click)="revoke()"
          >
            {{ t('revoke') }}
          </button>
        }
      </div>
    </section>
  `,
})
export class PlayerInvitation implements OnInit {
  private readonly apollo = inject(Apollo);
  private readonly transloco = inject(TranslocoService);
  private readonly origin = inject(DOCUMENT).location.origin;

  readonly groupName = input.required<string>();
  readonly player = input.required<GroupPlayer>();
  /** The player's link waiting to be used. */
  readonly invitation = input<Invitation | null>(null);
  readonly changed = output<Invitation | null>();
  readonly closed = output<void>();

  protected readonly link = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  protected readonly until = computed(() => {
    const invitation = this.invitation();
    return invitation
      ? new Intl.DateTimeFormat(this.transloco.getActiveLang(), {
          dateStyle: 'medium',
          timeStyle: 'short',
        }).format(new Date(invitation.expiresAt))
      : '';
  });

  constructor() {
    const element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    // Near the end of a long list the panel, and later the link in it, would open below the visible part
    afterRenderEffect(() => {
      this.link();
      element.scrollIntoView?.({ block: 'nearest' });
    });
  }

  ngOnInit(): void {
    const invitation = this.invitation();
    if (!invitation || expired(invitation)) {
      this.invite();
    }
  }

  protected invite(): void {
    this.start();
    this.apollo
      .mutate({
        mutation: InvitePlayerDocument,
        fetchPolicy: 'no-cache',
        variables: { playerId: this.player().id },
      })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          if (result.data) {
            const { token, invitation } = result.data.invitePlayer;
            this.link.set(`${this.origin}/invite/${token}`);
            this.changed.emit(invitation);
          }
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  protected revoke(): void {
    this.start();
    this.apollo
      .mutate({
        mutation: RevokeInvitationDocument,
        fetchPolicy: 'no-cache',
        variables: { playerId: this.player().id },
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.changed.emit(null);
          this.closed.emit();
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  private start(): void {
    this.busy.set(true);
    this.error.set(null);
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.error.set(error);
  }
}
