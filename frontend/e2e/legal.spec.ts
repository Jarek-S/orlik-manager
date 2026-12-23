import { expect, test } from '@playwright/test';

test('the footer leads to the privacy policy and the terms', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('link', { name: 'Polityka prywatności' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Polityka prywatności');
  await expect(page.getByRole('link', { name: 'jarek@orlik.net.pl' }).first()).toBeVisible();

  await page.getByRole('link', { name: 'Regulamin' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(
    'Regulamin serwisu Orlik Manager',
  );
});

test('keeps the header and the footer in place while a long page scrolls', async ({ page }) => {
  await page.goto('/terms');
  const main = page.getByRole('main');
  await expect(main.getByRole('heading', { level: 1 })).toBeVisible();
  await main.evaluate((element) => element.scrollTo(0, element.scrollHeight));

  await expect(page.getByRole('banner')).toBeInViewport({ ratio: 1 });
  await expect(page.getByRole('contentinfo')).toBeInViewport({ ratio: 1 });
  await expect(main.getByRole('heading', { level: 1 })).not.toBeInViewport();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollHeight - document.documentElement.clientHeight,
    ),
  ).toBe(0);

  // Another page starts from its top
  await page.getByRole('contentinfo').getByRole('link', { name: 'Polityka prywatności' }).click();
  await expect(page).toHaveURL(/\/privacy$/);
  await expect(main.getByRole('heading', { level: 1 })).toBeInViewport();
});
