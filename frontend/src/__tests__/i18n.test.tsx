import React from 'react';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { getDisplayLabel, i18n, LocaleProvider, useLocale, LOCALE_STORAGE_KEY } from '@/i18n';

function LocaleProbe() {
  const { locale, setLocale, t, formatNumber, formatCurrency, formatDate } = useLocale();
  return (
    <div>
      <span data-testid="locale">{locale}</span>
      <span>{t('navigation.dashboard')}</span>
      <span data-testid="minimum-quantity">{t('validation.minimumQuantity', { min: 5 })}</span>
      <span data-testid="product-count">{t('products.productsInCatalogue', { count: 3 })}</span>
      <span data-testid="english-fallback">{t('errors.fallbackOnly')}</span>
      <span data-testid="unknown-key">{t('errors.notDefined')}</span>
      <span data-testid="number">{formatNumber(1234.5)}</span>
      <span data-testid="currency">{formatCurrency(100)}</span>
      <span data-testid="date">{formatDate('2026-03-01T00:00:00Z')}</span>
      <button onClick={() => setLocale('am-ET')}>Amharic</button>
      <button onClick={() => setLocale('en')}>English</button>
    </div>
  );
}

describe('StockFlow internationalization', () => {
  beforeEach(async () => {
    localStorage.clear();
    await act(async () => { await i18n.changeLanguage('en'); });
  });

  it('defaults to English and falls back to English for missing keys', () => {
    render(<LocaleProvider><LocaleProbe /></LocaleProvider>);
    expect(screen.getByTestId('locale')).toHaveTextContent('en');
    expect(screen.getByText('Dashboard')).toBeInTheDocument();
    expect(screen.getByTestId('minimum-quantity')).toHaveTextContent('Minimum quantity is 5');
    expect(screen.getByTestId('product-count')).toHaveTextContent('3 products in catalogue');
    expect(screen.getByTestId('english-fallback')).toHaveTextContent('A safe English fallback');
    expect(screen.getByTestId('unknown-key')).toBeEmptyDOMElement();
  });

  it('switches to Amharic at runtime and persists the preference', async () => {
    const user = userEvent.setup();
    render(<LocaleProvider><LocaleProbe /></LocaleProvider>);

    await user.click(screen.getByRole('button', { name: 'Amharic' }));
    expect(await screen.findByText('ዳሽቦርድ')).toBeInTheDocument();
    expect(screen.getByTestId('locale')).toHaveTextContent('am-ET');
    expect(screen.getByTestId('minimum-quantity')).toHaveTextContent('ዝቅተኛው ብዛት 5 ነው');
    expect(localStorage.getItem(LOCALE_STORAGE_KEY)).toBe('am-ET');
    expect(document.documentElement.lang).toBe('am-ET');
    expect(document.documentElement.dir).toBe('ltr');
  });

  it('uses English fallback, interpolation, plural forms, and enum display labels', async () => {
    const user = userEvent.setup();
    render(<LocaleProvider><LocaleProbe /></LocaleProvider>);

    await user.click(screen.getByRole('button', { name: 'Amharic' }));
    expect(await screen.findByTestId('product-count')).toHaveTextContent('3 ምርቶች በዝርዝር ውስጥ');
    expect(screen.getByText('A safe English fallback')).toBeInTheDocument();
    expect(getDisplayLabel('PENDING', key => key === 'common.pending' ? 'በመጠባበቅ ላይ' : key))
      .toBe('በመጠባበቅ ላይ');
  });

  it('restores a saved valid locale', async () => {
    localStorage.setItem(LOCALE_STORAGE_KEY, 'am-ET');
    render(<LocaleProvider><LocaleProbe /></LocaleProvider>);
    expect(await screen.findByText('ዳሽቦርድ')).toBeInTheDocument();
    expect(screen.getByTestId('locale')).toHaveTextContent('am-ET');
  });

  it('ignores an invalid stored locale and uses English', async () => {
    localStorage.setItem(LOCALE_STORAGE_KEY, 'fr');
    render(<LocaleProvider><LocaleProbe /></LocaleProvider>);
    await act(async () => {});
    expect(screen.getByTestId('locale')).toHaveTextContent('en');
  });

  it('provides locale-aware number and currency formatting', () => {
    render(<LocaleProvider><LocaleProbe /></LocaleProvider>);
    expect(screen.getByTestId('number')).not.toBeEmptyDOMElement();
    expect(screen.getByTestId('currency')).not.toBeEmptyDOMElement();
    expect(screen.getByTestId('date')).not.toBeEmptyDOMElement();
  });
});
