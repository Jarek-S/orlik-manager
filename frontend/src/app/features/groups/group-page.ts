import { Component, computed, inject, input, linkedSignal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowLeft, lucidePencil } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import {
  GroupDocument,
  type GroupFieldsFragment,
  GroupInvitationsDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CloseGroup } from './close-group';
import { FormerPlayers } from './former-players';
import { GroupPitches } from './group-pitches';
import { LeaveGroup } from './leave-group';
import { type GroupPlayer, PlayerForm } from './player-form';
import { expired, type Invitation, PlayerInvitation } from './player-invitation';

/**
 * A group for its members (`/groups/<id>`): its players and their roles. The owner and admins manage
 * and invite them, the others change only their own profile.
 */
@Component({
  selector: 'app-group-page',
  imports: [
    TranslocoDirective,
    RouterLink,
    HlmButton,
    ApiError,
    NgIcon,
    PlayerForm,
    FormerPlayers,
    GroupPitches,
    LeaveGroup,
    CloseGroup,
    PlayerInvitation,
  ],
  providers: [provideIcons({ lucideArrowLeft, lucidePencil })],
  host: { class: 'flex min-h-0 flex-col' },
  template: `
    <div *transloco="let t; prefix: 'groups'" class="panel-page items-center">
      @if (group.isLoading()) {
        <p class="text-muted-foreground">{{ t('page.loading') }}</p>
      } @else if (group.error()) {
        <section class="glass-panel flex w-full max-w-md flex-col gap-4 p-6">
          <p class="font-medium">{{ t('page.error') }}</p>
          <app-api-error [error]="group.error()" />
          <a hlmBtn routerLink="/" class="self-start">{{ t('page.back') }}</a>
        </section>
      } @else if (group.value(); as group) {
        <section
          aria-labelledby="group-title"
          class="glass-panel flex min-h-0 w-full max-w-xl flex-col gap-6 p-6"
        >
          <header class="flex shrink-0 flex-col gap-1">
            <a
              routerLink="/"
              class="mb-2 flex items-center gap-1.5 self-start text-sm text-muted-foreground hover:text-foreground hover:underline"
            >
              <ng-icon name="lucideArrowLeft" aria-hidden="true" />
              {{ t('page.back') }}
            </a>
            <h1 id="group-title" class="text-2xl font-semibold wrap-break-word">
              {{ group.name }}
            </h1>
            <p class="text-sm text-muted-foreground" data-testid="my-role">
              {{
                group.myRole
                  ? t('page.myRole', { role: t('role.' + group.myRole) })
                  : t('page.operator')
              }}
            </p>
            @if (group.closedAt) {
              <p class="mt-2 rounded-md border border-white/15 px-4 py-3" data-testid="closed">
                {{ t('page.closed', { date: date(group.closedAt) }) }}
                {{ group.myRole === 'OWNER' ? t('page.closedOwner') : t('page.closedMember') }}
              </p>
            }
            <a
              hlmBtn
              variant="outline"
              size="sm"
              class="my-2 self-start"
              [routerLink]="['/groups', group.id, 'matches']"
              >{{ t('page.matches') }}</a
            >
            @if (group.myRole === 'OWNER') {
              <app-close-group [group]="group" (changed)="show($event)" />
            } @else if (group.myRole) {
              <app-leave-group [groupId]="group.id" />
            }
          </header>
          <div class="flex min-h-0 flex-col gap-2">
            <div class="flex min-h-8 shrink-0 items-center justify-between gap-3">
              <h2 class="font-semibold">
                {{ t('page.players', { count: group.players.length }) }}
              </h2>
              @if (manages() && open() !== 'new') {
                <button hlmBtn size="sm" type="button" (click)="open.set('new')">
                  {{ t('player.add') }}
                </button>
              }
            </div>
            @if (manages() && open() === 'new') {
              <app-player-form
                class="shrink-0"
                [group]="group"
                (changed)="this.group.set($event)"
                (closed)="open.set(null)"
              />
            }
            @if (manages() && invitations.error()) {
              <app-api-error class="shrink-0" [error]="invitations.error()" />
            }
            <div class="panel-list">
              <ul class="flex flex-col gap-1" data-testid="players">
                @for (player of group.players; track player.id) {
                  <li class="border-t border-white/15 py-2">
                    @if (mayEdit(player) && open() === player.id) {
                      <app-player-form
                        [group]="group"
                        [player]="player"
                        (changed)="this.group.set($event)"
                        (closed)="open.set(null)"
                      />
                    } @else if (manages() && open() === 'invite ' + player.id) {
                      <app-player-invitation
                        [groupName]="group.name"
                        [player]="player"
                        [invitation]="invitationOf(player)"
                        (changed)="setInvitation(player, $event)"
                        (closed)="open.set(null)"
                      />
                    } @else {
                      <div class="flex min-h-8 items-center gap-3">
                        @if (numbered()) {
                          <span
                            class="w-6 shrink-0 text-right text-muted-foreground tabular-nums"
                            >{{ player.shirtNumber }}</span
                          >
                        }
                        <div class="min-w-0 flex-1 sm:flex sm:items-center sm:gap-3">
                          <p class="wrap-break-word sm:flex-1">
                            {{ player.displayName }}
                            @if (player.me) {
                              <span class="text-sm text-muted-foreground"
                                >({{ t('page.me') }})</span
                              >
                            }
                            @if (details(player); as details) {
                              <span class="block text-sm text-muted-foreground">{{ details }}</span>
                            }
                          </p>
                          @if (manages() && !player.hasAccount) {
                            <p class="text-sm text-muted-foreground sm:shrink-0">
                              @if (invitationOf(player); as invitation) {
                                {{
                                  invitationExpired(invitation)
                                    ? t('player.inviteExpired')
                                    : t('player.invited', { until: day(invitation) })
                                }}
                              } @else {
                                {{ t('player.noAccount') }}
                              }
                            </p>
                          }
                        </div>
                        @if (player.role !== 'PLAYER') {
                          <span class="shrink-0 text-sm text-primary">{{
                            t('role.' + player.role)
                          }}</span>
                        }
                        @if (manages() && !player.hasAccount) {
                          <button
                            hlmBtn
                            variant="outline"
                            size="sm"
                            type="button"
                            class="shrink-0"
                            [disabled]="!invitations.hasValue()"
                            [attr.aria-label]="t('player.inviteName', { name: player.displayName })"
                            (click)="open.set('invite ' + player.id)"
                          >
                            {{ t('player.invite') }}
                          </button>
                        }
                        @if (mayEdit(player)) {
                          <button
                            hlmBtn
                            variant="ghost"
                            size="icon-sm"
                            type="button"
                            class="shrink-0"
                            [attr.aria-label]="t('player.edit', { name: player.displayName })"
                            (click)="open.set(player.id)"
                          >
                            <ng-icon name="lucidePencil" aria-hidden="true" />
                          </button>
                        }
                      </div>
                    }
                  </li>
                }
              </ul>
              <app-group-pitches [groupId]="group.id" [manages]="manages()" />
              @if (group.formerPlayers?.length) {
                <app-former-players
                  [players]="group.formerPlayers!"
                  [readOnly]="!manages()"
                  (changed)="this.group.set($event)"
                />
              }
            </div>
          </div>
        </section>
      }
    </div>
  `,
})
export class GroupPage {
  private readonly apollo = inject(Apollo);
  private readonly transloco = inject(TranslocoService);

  /** Route parameter. */
  readonly id = input.required<string>();

  protected readonly group = rxResource({
    params: () => this.id(),
    stream: ({ params: id }) =>
      this.apollo
        .query({ query: GroupDocument, variables: { id }, fetchPolicy: 'network-only' })
        .pipe(map((result) => result.data?.group ?? null)),
  });

  /**
   * The signed-in user runs the group and it is open; the backend (`GroupAccess`) decides, this only hides what would
   * fail.
   */
  protected readonly manages = computed(() => {
    const group = this.group.hasValue() ? this.group.value() : null;
    return !group?.closedAt && (group?.myRole === 'OWNER' || group?.myRole === 'ADMIN');
  });
  /** As `GroupAccess.requireProfileChange`: one's own profile, or anybody's for whoever runs the group. */
  protected mayEdit(player: GroupPlayer): boolean {
    return this.manages() || (player.me && !this.group.value()?.closedAt);
  }

  /** The given ones of the birth year, height and weight, e.g. "1985 · 180 cm"; empty if none or not for this user. */
  protected details({ details }: GroupPlayer): string {
    return [
      details?.birthYear,
      details?.heightCm && `${details.heightCm} cm`,
      details?.weightKg && `${details.weightKg} kg`,
    ]
      .filter(Boolean)
      .join(' · ');
  }

  /** Links waiting to be used, for those who may invite. */
  protected readonly invitations = rxResource({
    params: () => (this.manages() ? this.id() : undefined),
    stream: ({ params: groupId }) =>
      this.apollo
        .query({
          query: GroupInvitationsDocument,
          variables: { groupId },
          fetchPolicy: 'network-only',
        })
        .pipe(map((result): readonly Invitation[] => result.data?.groupInvitations ?? [])),
  });
  protected readonly invitationExpired = expired;
  /** Room for shirt numbers only when somebody has one. */
  protected readonly numbered = computed(
    () =>
      this.group.hasValue() && !!this.group.value()?.players.some((player) => player.shirtNumber),
  );
  /** What is open: `new` (a new player's form), a player's id (their form) or `invite <id>` (their invitation). */
  protected readonly open = linkedSignal<string, string | null>({
    source: this.id,
    computation: () => null,
  });

  /** After closing the group or opening it again. */
  protected show(group: GroupFieldsFragment): void {
    this.open.set(null);
    this.group.set(group);
  }

  protected invitationOf(player: GroupPlayer): Invitation | null {
    const invitations = this.invitations.hasValue() ? this.invitations.value() : [];
    return invitations.find((invitation) => invitation.playerId === player.id) ?? null;
  }

  protected setInvitation(player: GroupPlayer, invitation: Invitation | null): void {
    this.invitations.update((invitations) => [
      ...(invitations ?? []).filter((other) => other.playerId !== player.id),
      ...(invitation ? [invitation] : []),
    ]);
  }

  protected date(time: string): string {
    return new Intl.DateTimeFormat(this.transloco.getActiveLang(), { dateStyle: 'long' }).format(
      new Date(time),
    );
  }

  /** The last day of the link, e.g. "30.12". */
  protected day(invitation: Invitation): string {
    return new Intl.DateTimeFormat(this.transloco.getActiveLang(), {
      day: 'numeric',
      month: 'numeric',
    }).format(new Date(invitation.expiresAt));
  }
}
