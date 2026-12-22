'use client';

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { I18nextProvider, useTranslation } from 'react-i18next';
import { DEFAULT_LOCALE, LEGACY_LOCALE_STORAGE_KEY, LOCALE_STORAGE_KEY, isSupportedLocale, SUPPORTED_LOCALES } from './config';
import { getDictionary } from './dictionaries';
import type { Dictionary, SupportedLocale, TranslationParams } from './types';
import i18next, { ensureLocaleLoaded, getFormattingLocale } from './client';

interface LocaleContextValue {
  locale: SupportedLocale;
  setLocale: (locale: SupportedLocale) => void;
  t: (key: string, params?: TranslationParams) => string;
  dictionary: Dictionary;
  formatDate: (value: string | number | Date, options?: Intl.DateTimeFormatOptions) => string;
  formatNumber: (value: number, options?: Intl.NumberFormatOptions) => string;
  formatCurrency: (value: number, currency?: string) => string;
}

const LocaleContext = createContext<LocaleContextValue | undefined>(undefined);

function translateWithFallback(
  translateFn: (key: string, options?: Record<string, unknown>) => unknown,
  key: string,
  params?: TranslationParams,
): string {
  const [namespace, ...rest] = key.split('.');
  if (rest.length === 0) return '';
  const subKey = rest.join('.');
  if (i18next.exists(subKey, { ns: namespace, ...params })) {
    const translated = translateFn(subKey, { ns: namespace, ...params, defaultValue: '' });
    if (translated) return String(translated);
  }
  if (i18next.exists(subKey, { ns: namespace, ...params, lng: DEFAULT_LOCALE })) {
    return String(i18next.t(subKey, { ns: namespace, ...params, lng: DEFAULT_LOCALE, defaultValue: '' }));
  }
  return '';
}

const dateFormatterCache = new Map<string, Intl.DateTimeFormat>();
const numberFormatterCache = new Map<string, Intl.NumberFormat>();

function getCachedDateFormatter(locale: string, options?: Intl.DateTimeFormatOptions): Intl.DateTimeFormat {
  const key = `${locale}:${options ? JSON.stringify(options) : ''}`;
  let formatter = dateFormatterCache.get(key);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat(locale, options);
    dateFormatterCache.set(key, formatter);
  }
  return formatter;
}

function getCachedNumberFormatter(locale: string, options?: Intl.NumberFormatOptions): Intl.NumberFormat {
  const key = `${locale}:${options ? JSON.stringify(options) : ''}`;
  let formatter = numberFormatterCache.get(key);
  if (!formatter) {
    formatter = new Intl.NumberFormat(locale, options);
    numberFormatterCache.set(key, formatter);
  }
  return formatter;
}

const fallbackDictionary = getDictionary(DEFAULT_LOCALE);
const fallbackValue: LocaleContextValue = {
  locale: DEFAULT_LOCALE,
  setLocale: () => undefined,
  t: (key, params) =>
    translateWithFallback(
      (subKey, options) => i18next.t(subKey, { ...options, lng: DEFAULT_LOCALE }),
      key,
      params,
    ),
  dictionary: fallbackDictionary,
  formatDate: (value, options) => getCachedDateFormatter('en-ET-u-ca-gregory', options).format(new Date(value)),
  formatNumber: (value, options) => getCachedNumberFormatter('en-ET', options).format(value),
  formatCurrency: (value, currency = 'ETB') =>
    getCachedNumberFormatter('en-ET', { style: 'currency', currency }).format(value),
};

export function LocaleProvider({ children }: { children: React.ReactNode }) {
  return (
    <I18nextProvider i18n={i18next}>
      <LocaleContextProvider>{children}</LocaleContextProvider>
    </I18nextProvider>
  );
}

function LocaleContextProvider({ children }: { children: React.ReactNode }) {
  const { t: translate } = useTranslation();
  const rawLocale = i18next.resolvedLanguage ?? i18next.language;
  const locale: SupportedLocale = isSupportedLocale(rawLocale) ? rawLocale : DEFAULT_LOCALE;

  const [mounted, setMounted] = useState(false);

  useEffect(() => {
    const stored = localStorage.getItem(LOCALE_STORAGE_KEY)
      ?? localStorage.getItem(LEGACY_LOCALE_STORAGE_KEY);
    const current = i18next.resolvedLanguage ?? i18next.language;
    if (isSupportedLocale(stored)) {
      localStorage.setItem(LOCALE_STORAGE_KEY, stored);
      if (current !== stored) {
        void ensureLocaleLoaded(stored).then(() => i18next.changeLanguage(stored));
      }
    } else {
      if (stored) localStorage.removeItem(LOCALE_STORAGE_KEY);
      if (current !== DEFAULT_LOCALE) {
        void i18next.changeLanguage(DEFAULT_LOCALE);
      }
    }
    setMounted(true);
  }, []);

  useEffect(() => {
    if (!mounted) return;
    document.documentElement.lang = locale;
    document.documentElement.dir = 'ltr';
  }, [locale, mounted]);

  const setLocale = useCallback((next: SupportedLocale) => {
    if (!SUPPORTED_LOCALES.includes(next)) return;
    localStorage.setItem(LOCALE_STORAGE_KEY, next);
    document.cookie = `${LOCALE_STORAGE_KEY}=${next}; path=/; max-age=31536000; SameSite=Lax`;
    void ensureLocaleLoaded(next).then(() => i18next.changeLanguage(next));
  }, []);

  const dictionary = getDictionary(locale);
  const value = useMemo<LocaleContextValue>(() => {
    const t = (key: string, params?: TranslationParams) =>
      translateWithFallback((subKey, options) => translate(subKey, options), key, params);
    const formattingLocale = getFormattingLocale();
    return {
      locale,
      setLocale,
      t,
      dictionary,
      formatDate: (value, options) => getCachedDateFormatter(formattingLocale, options).format(new Date(value)),
      formatNumber: (value, options) => getCachedNumberFormatter(formattingLocale, options).format(value),
      formatCurrency: (value, currency = 'ETB') =>
        getCachedNumberFormatter(formattingLocale, { style: 'currency', currency }).format(value),
    };
  }, [locale, dictionary, setLocale, translate]);

  return <LocaleContext.Provider value={value}>{children}</LocaleContext.Provider>;
}

export function useLocale() {
  const context = useContext(LocaleContext);
  return context ?? fallbackValue;
}
