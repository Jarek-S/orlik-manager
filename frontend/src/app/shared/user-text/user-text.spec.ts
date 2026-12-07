import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { AllowedText, allowedText, cleanText, letterRequired } from './user-text';

/** The same cases as the backend's `UserTextTests`: both sides must agree. */
describe('allowedText', () => {
  it.each([
    'Jan',
    'Jan Kowalski',
    'Łukasz Ż.',
    "O'Neill",
    'D’Artagnan',
    'Anna-Maria',
    'Kuba 2',
    'Jürgen Groß',
    'Řehoř',
    'Олександр',
    'Nguyễn',
  ])('keeps the name %s', (name) => {
    expect(allowedText('name', name)).toBe(name);
  });

  it.each([
    ['Jan\u00A0Kowalski', 'Jan Kowalski'],
    ['Jan\u200B', 'Jan'],
    ['\u200BJan', 'Jan'],
    ['Jan\u200DKowalski', 'JanKowalski'],
    ['Jan\uFEFF', 'Jan'],
    ['Jan\u0000', 'Jan'],
    ['Jan\u202E', 'Jan'],
    ['Jan\tKowalski', 'Jan Kowalski'],
    ['Jan\nKowalski', 'Jan Kowalski'],
    ['Kuba ⚽', 'Kuba '],
    ['Kuba 😀', 'Kuba '],
    ['<b>Jan</b>', 'bJanb'],
    ['jan@orlik', 'janorlik'],
    ['Jan, Ola', 'Jan Ola'],
    ['a\u0301\u0301\u0301', 'á\u0301\u0301'],
    ['\u0301Jan', 'Jan'],
    ['1\u20E3', '1'],
    ['  Jan   Kowalski', 'Jan Kowalski'],
    ['Cafe\u0301', 'Café'],
  ])('keeps of %j only %j in a name', (typed, kept) => {
    expect(allowedText('name', typed)).toBe(kept);
  });

  it.each([
    'Orlik Słoneczna',
    'SP nr 12, ul. Szkolna 3/5',
    'Hala „Arena” (boisko B)',
    'Orlik #2 & hala',
    'Boisko: 40 na 20? Tak!',
    'Stadion °C +5',
  ])('keeps the place %s', (place) => {
    expect(allowedText('line', place)).toBe(place);
  });

  it('keeps a place on one line, without emoji, markup and other symbols', () => {
    expect(allowedText('line', 'Orlik\nSłoneczna ⚽ <script>')).toBe('Orlik Słoneczna script');
    expect(allowedText('line', 'Orlik [B] ¿_× ~‽ 2')).toBe('Orlik B 2');
  });

  it('keeps at most one empty line in a row in a note', () => {
    expect(allowedText('lines', 'Zbiórka\n\n\n\nPłatne')).toBe('Zbiórka\n\nPłatne');
    expect(allowedText('lines', 'Zbiórka\n \n  \nPłatne')).toBe('Zbiórka\n\nPłatne');
  });

  it('keeps a note on several lines, without spaces at their ends', () => {
    expect(allowedText('lines', 'Zbiórka 19:50!  \r\nPłatne 15 zł (BLIK) — 600 100 200. ⚽')).toBe(
      'Zbiórka 19:50!\nPłatne 15 zł (BLIK) — 600 100 200. ',
    );
    expect(allowedText('lines', '100% obecności, e-mail: jan@orlik.net.pl\n1 = 2')).toBe(
      '100% obecności, e-mail: jan@orlik.net.pl\n1 = 2',
    );
  });
});

describe('cleanText', () => {
  it('leaves single spaces, nothing around the text and its lines, accents joined', () => {
    expect(cleanText(' Jan  Kowalski ')).toBe('Jan Kowalski');
    expect(cleanText('Zbiórka 19:50 \n  Płatne')).toBe('Zbiórka 19:50\nPłatne');
    expect(cleanText('Cafe\u0301')).toBe('Café');
  });
});

describe('letterRequired', () => {
  it.each([
    ['', null],
    ['Jan', null],
    ['...', { letter: true }],
    ['12', { letter: true }],
  ])('for %j gives %j', (value, errors) => {
    expect(letterRequired(new FormControl(value))).toEqual(errors);
  });
});

@Component({
  imports: [ReactiveFormsModule, AllowedText],
  template: `<input appAllowedText="name" [formControl]="name" /><textarea
      appAllowedText="lines"
    ></textarea>`,
})
class Host {
  readonly name = new FormControl('', { nonNullable: true });
}

describe('AllowedText', () => {
  function type(
    element: HTMLInputElement | HTMLTextAreaElement,
    value: string,
    init?: InputEventInit,
  ) {
    element.value = value;
    element.dispatchEvent(new InputEvent('input', init));
  }

  it('keeps out what is not allowed, in the field and in its form control', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const input = (fixture.nativeElement as HTMLElement).querySelector('input')!;

    type(input, 'Jan\u00A0Kowalski ⚽');

    expect(input.value).toBe('Jan Kowalski ');
    expect(fixture.componentInstance.name.value).toBe('Jan Kowalski ');
  });

  it('works without a form control and keeps line breaks where allowed', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const textarea = (fixture.nativeElement as HTMLElement).querySelector('textarea')!;

    type(textarea, 'Zbiórka\u200B\n19:50');

    expect(textarea.value).toBe('Zbiórka\n19:50');
  });

  it('leaves the text alone while a character is being composed', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const input = (fixture.nativeElement as HTMLElement).querySelector('input')!;

    type(input, 'Jan\u00A0', { isComposing: true });
    expect(input.value).toBe('Jan\u00A0');

    input.dispatchEvent(new CompositionEvent('compositionend'));
    expect(input.value).toBe('Jan ');
  });
});
