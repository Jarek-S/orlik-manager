import {
  Component,
  computed,
  DOCUMENT,
  inject,
  input,
  linkedSignal,
  output,
  signal,
} from '@angular/core';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { Apollo } from 'apollo-angular';
import {
  ChooseQuickListSelectorDocument,
  type QuickListFieldsFragment,
  RenewQuickListSelectorLinkDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import { selectorLink } from './links';

/** The select's value for nobody: the organizer picks the teams. */
const NOBODY = '';

/**
 * In the organizer panel: who picks the teams of the current date — the organizer (nobody chosen) or one person on
 * the list or the waiting list, like a group's selector. The chosen person's browser (the one they signed up with)
 * picks the teams at once; for somebody the organizer added, or on another phone, the organizer sends the selector
 * link. A new date starts without a selector. Each change gives the whole list back through `changed`.
 */
@Component({
  selector: 'app-selector-chooser',
  imports: [TranslocoDirective, HlmButton, HlmSelectImports, ApiError, CopyLink],
  template: `
    <div
      *transloco="let t; prefix: 'quickList.selector'"
      class="flex flex-col gap-2"
      data-testid="selector-chooser"
    >
      <label for="qp-selector" class="font-medium">{{ t('label') }}</label>
      <hlm-select
        [value]="chosen()"
        [itemToString]="nameOf"
        [disabled]="busy()"
        (valueChange)="choose($any($event))"
      >
        <hlm-select-trigger buttonId="qp-selector" [class]="fieldClass">
          <hlm-select-value />
        </hlm-select-trigger>
        <hlm-select-content *hlmSelectPortal class="max-h-72">
          <hlm-select-group>
            <hlm-select-item [value]="nobody">{{ t('organizer') }}</hlm-select-item>
            @for (signup of signups(); track signup.id) {
              <hlm-select-item [value]="signup.id">{{ signup.name }}</hlm-select-item>
            }
          </hlm-select-group>
        </hlm-select-content>
      </hlm-select>

      @if (selector(); as selector) {
        <p class="text-sm text-muted-foreground" data-testid="selector-hint">
          {{ t('hint', { name: selector.name }) }}
        </p>
        @if (link(); as link) {
          <div class="flex flex-col gap-2" data-testid="selector-link">
            <p class="text-sm font-medium">{{ t('linkHint', { name: selector.name }) }}</p>
            <app-copy-link
              [url]="link"
              [label]="t('copyLink')"
              [shareLabel]="t('shareLink')"
              [shareTitle]="t('shareTitle', { venue: list().match.venue })"
              variant="outline"
            />
          </div>
        } @else {
          <div class="flex flex-col items-start gap-1">
            <button
              hlmBtn
              variant="outline"
              type="button"
              aria-describedby="qp-selector-link-hint"
              [disabled]="busy()"
              (click)="renewLink()"
            >
              {{ t('createLink') }}
            </button>
            <p id="qp-selector-link-hint" class="text-sm text-muted-foreground">
              {{ t('createLinkHint') }}
            </p>
          </div>
        }
      }

      @if (error()) {
        <app-api-error [error]="error()" />
      }
    </div>
  `,
})
export class SelectorChooser {
  private readonly apollo = inject(Apollo);
  private readonly origin = inject(DOCUMENT).location.origin;
  private readonly transloco = inject(TranslocoService);

  readonly list = input.required<QuickListFieldsFragment>();
  readonly changed = output<QuickListFieldsFragment>();

  protected readonly nobody = NOBODY;
  protected readonly fieldClass =
    'h-auto w-full rounded-md border-input bg-(--navy-950)/60 px-3 py-2 text-base font-normal dark:bg-(--navy-950)/60 dark:hover:bg-(--navy-950)/80';
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** Everybody on the list, then on the waiting list. */
  protected readonly signups = computed(() => this.list().match.signups);
  protected readonly selector = computed(
    () => this.signups().find((signup) => signup.selector) ?? null,
  );
  /** The selector link just made — shown while the same person is chosen (it cannot be shown again). */
  protected readonly link = linkedSignal<string | undefined, string | null>({
    source: () => this.selector()?.id,
    computation: () => null,
  });
  protected readonly chosen = computed(() => this.selector()?.id ?? NOBODY);
  /** The select shows the chosen name, or that the organizer picks the teams. */
  protected readonly nameOf = (value: unknown): string =>
    this.signups().find((signup) => signup.id === value)?.name ??
    this.transloco.translate('quickList.selector.organizer');

  protected choose(value: string | null): void {
    const signupId = value || null;
    if (this.busy() || signupId === (this.selector()?.id ?? null)) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: ChooseQuickListSelectorDocument,
        fetchPolicy: 'no-cache',
        variables: { token: this.list().token, signupId },
      })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          const list = result.data?.chooseQuickListSelector;
          if (list) {
            this.changed.emit(list);
          }
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }

  protected renewLink(): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: RenewQuickListSelectorLinkDocument,
        fetchPolicy: 'no-cache',
        variables: { token: this.list().token },
      })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          const token = result.data?.renewQuickListSelectorLink;
          if (token) {
            this.link.set(selectorLink(this.origin, token));
          }
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }
}
