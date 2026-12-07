import { Directive, ElementRef, inject, input } from '@angular/core';
import { type AbstractControl, NgControl, type ValidationErrors } from '@angular/forms';

/**
 * What people may type: the same allow-list as the backend's `common.UserText`, which refuses a request with anything
 * else. Letters of any alphabet with at most two accents written apart; no emoji, no invisible or control characters.
 *
 * - `name` (a person, a team): also digits, spaces and `. ' ’ -`;
 * - `line` (a place): also digits, spaces and `. , : ; ! ? ( ) " „ ” ' ’ / & # @ % * + = € $ £ ° – — -`;
 * - `lines` (a note): like `line`, on several lines, at most one empty line in a row.
 */
export type TextKind = 'name' | 'line' | 'lines';

const LETTER = /\p{L}/u;
const MARK = /[\p{Mn}\p{Mc}]/u;
const SPACE = /[\p{Zs}\t]/u;
const OTHER: Record<TextKind, RegExp> = {
  name: /[0-9.'’-]/u,
  line: /[0-9.,:;!?()"„”'’/&#@%*+=€$£°–—-]/u,
  lines: /[0-9.,:;!?()"„”'’/&#@%*+=€$£°–—-]/u,
};
/** Accents written apart, at most this many after a letter (more is "Zalgo" text piling up over the line). */
const MAX_MARKS = 2;

/**
 * The text with only what is allowed, as it is typed: any space (a non-breaking one too) becomes a plain one, never
 * two in a row nor one at the start; a line break where only one line is allowed becomes a space; other characters
 * go. Spaces at the end stay — the next word comes after them.
 */
export function allowedText(kind: TextKind, value: string): string {
  let kept = '';
  let marks = -1; // -1: not right after a letter
  for (const character of value.normalize('NFC')) {
    if (LETTER.test(character)) {
      kept += character;
      marks = 0;
      continue;
    }
    if (MARK.test(character)) {
      if (marks >= 0 && marks < MAX_MARKS) {
        kept += character;
        marks++;
      }
      continue;
    }
    marks = -1;
    if (character === '\n' && kind === 'lines') {
      // At most one empty line in a row
      kept = kept.replace(/ +$/, '');
      if (!kept.endsWith('\n\n')) {
        kept += '\n';
      }
    } else if (character === '\n' || SPACE.test(character)) {
      if (kept && !kept.endsWith(' ') && !kept.endsWith('\n')) {
        kept += ' ';
      }
    } else if (OTHER[kind].test(character)) {
      kept += character;
    }
  }
  return kept;
}

/** The form sent: like the backend keeps it — single spaces, none around the text and its lines. */
export function cleanText(value: string): string {
  return value
    .normalize('NFC')
    .replace(/ {2,}/g, ' ')
    .replace(/ *\n */g, '\n')
    .trim();
}

/** A name or a place needs a letter: "..." or "12" names nobody. Empty passes (that is `required`'s business). */
export function letterRequired(control: AbstractControl<string | null>): ValidationErrors | null {
  const value = control.value ?? '';
  return !value.trim() || LETTER.test(value) ? null : { letter: true };
}

/**
 * Keeps out of an `<input>` or `<textarea>` what the kind does not allow, as it is typed or pasted (not in the middle
 * of composing a character on a phone keyboard: changing the text then breaks the keyboard). With a form control the
 * control gets the kept text too.
 */
@Directive({
  selector: 'input[appAllowedText], textarea[appAllowedText]',
  host: { '(input)': 'filter($event)', '(compositionend)': 'filter($event)' },
})
export class AllowedText {
  readonly appAllowedText = input.required<TextKind>();

  private readonly element =
    inject<ElementRef<HTMLInputElement | HTMLTextAreaElement>>(ElementRef).nativeElement;
  private readonly control = inject(NgControl, { self: true, optional: true });

  protected filter(event: Event): void {
    if ((event as InputEvent).isComposing) {
      return;
    }
    const value = this.element.value;
    const kept = allowedText(this.appAllowedText(), value);
    if (kept === value) {
      return;
    }
    const caret = allowedText(
      this.appAllowedText(),
      value.slice(0, this.element.selectionStart ?? value.length),
    ).length;
    this.element.value = kept;
    this.control?.control?.setValue(kept);
    this.element.setSelectionRange(caret, caret);
  }
}
