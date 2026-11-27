import { Component, effect, inject, input } from '@angular/core';
import { TranslocoService } from '@jsverse/transloco';

/** Wraps every story and switches Transloco to the language picked in Storybook's toolbar. */
@Component({
  selector: 'app-story-language',
  template: '<ng-content />',
})
export class StoryLanguage {
  private readonly transloco = inject(TranslocoService);

  readonly lang = input('pl');

  constructor() {
    effect(() => this.transloco.setActiveLang(this.lang()));
  }
}
