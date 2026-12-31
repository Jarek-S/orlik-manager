import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  AddPitchDocument,
  DeletePitchDocument,
  GroupPitchesDocument,
  UpdatePitchDocument,
} from '../../core/graphql/generated';
import { GroupPitches } from './group-pitches';

describe('GroupPitches', () => {
  let apollo: ApolloTestingController;
  const orlik = {
    __typename: 'Pitch' as const,
    id: 'b1',
    name: 'Orlik Północ',
    address: 'ul. Sportowa 1',
    surface: 'ARTIFICIAL_GRASS' as const,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  async function open(manages: boolean, groupPitches = [orlik]) {
    const fixture = TestBed.createComponent(GroupPitches);
    fixture.componentRef.setInput('groupId', 'g1');
    fixture.componentRef.setInput('manages', manages);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      await fixture.whenStable();
      fixture.detectChanges();
    };
    apollo.expectNone(GroupPitchesDocument);
    const details = page.querySelector('details')!;
    details.open = true;
    details.dispatchEvent(new Event('toggle'));
    fixture.detectChanges();
    const operation = apollo.expectOne(GroupPitchesDocument);
    expect(operation.operation.variables).toEqual({ groupId: 'g1' });
    operation.flushData({ groupPitches });
    await settle();
    return { page, settle };
  }

  function click(page: HTMLElement, name: string) {
    [...page.querySelectorAll('button')]
      .find((button) => (button.getAttribute('aria-label') ?? button.textContent?.trim()) === name)!
      .click();
  }

  function type(page: HTMLElement, control: string, value: string) {
    const field = page.querySelector<HTMLInputElement>(`[formcontrolname="${control}"]`)!;
    field.value = value;
    field.dispatchEvent(new Event(control === 'surface' ? 'change' : 'input'));
  }

  function items(page: HTMLElement) {
    return [...page.querySelectorAll('li')].map((item) =>
      item.textContent?.replace(/\s+/g, ' ').trim(),
    );
  }

  it('is only a list for a member', async () => {
    const { page } = await open(false);

    expect(items(page)).toEqual(['Orlik Północ Sztuczna trawa · ul. Sportowa 1']);
    expect(page.querySelector('button')).toBeNull();
  });

  it('adds a pitch, which needs a name but no address', async () => {
    const { page, settle } = await open(true, []);
    expect(page.textContent).toContain('Dodaj pierwsze');
    click(page, 'Dodaj boisko');
    await settle();
    click(page, 'Dodaj');
    await settle();
    apollo.expectNone(AddPitchDocument);
    expect(page.textContent).toContain('Wpisz nazwę');

    type(page, 'name', ' Hala  sportowa ');
    type(page, 'surface', 'INDOOR');
    click(page, 'Dodaj');
    const operation = apollo.expectOne(AddPitchDocument);
    expect(operation.operation.variables).toEqual({
      groupId: 'g1',
      input: { name: 'Hala sportowa', address: null, surface: 'INDOOR' },
    });
    operation.flushData({
      addPitch: [{ ...orlik, name: 'Hala sportowa', address: null, surface: 'INDOOR' }],
    });
    await settle();

    expect(items(page)).toEqual(['Hala sportowa Hala']);
    expect(page.querySelector('form')).toBeNull();
  });

  it('changes a pitch', async () => {
    const { page, settle } = await open(true);
    click(page, 'Edytuj: Orlik Północ');
    await settle();
    type(page, 'address', '');
    click(page, 'Zapisz');
    const operation = apollo.expectOne(UpdatePitchDocument);
    expect(operation.operation.variables).toEqual({
      pitchId: 'b1',
      input: { name: 'Orlik Północ', address: null, surface: 'ARTIFICIAL_GRASS' },
    });
    operation.flushData({ updatePitch: [{ ...orlik, address: null }] });
    await settle();

    expect(items(page)).toEqual(['Orlik Północ Sztuczna trawa']);
  });

  it('deletes a pitch only after a confirmation', async () => {
    const { page, settle } = await open(true);
    click(page, 'Edytuj: Orlik Północ');
    await settle();
    click(page, 'Usuń boisko');
    await settle();
    apollo.expectNone(DeletePitchDocument);
    click(page, 'Tak, usuń');
    const operation = apollo.expectOne(DeletePitchDocument);
    expect(operation.operation.variables).toEqual({ pitchId: 'b1' });
    operation.flushData({ deletePitch: [] });
    await settle();

    expect(items(page)).toEqual([]);
  });

  it('shows why nothing was added and keeps the form', async () => {
    const { page, settle } = await open(true);
    click(page, 'Dodaj boisko');
    await settle();
    type(page, 'name', 'Plaża');
    click(page, 'Dodaj');
    apollo
      .expectOne(AddPitchDocument)
      .graphqlErrors([
        { message: 'x', extensions: { code: 'PITCH_LIMIT', parameters: { max: 20 } } },
      ]);
    await settle();

    expect(page.querySelector('[role="alert"]')?.textContent).toContain('najwyżej 20');
    expect(page.querySelector('form')).not.toBeNull();
  });
});
