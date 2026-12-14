import type { SupportedLocale } from './types';

export const SUPPORTED_LOCALES: readonly SupportedLocale[] = ['en', 'am-ET'];
export const DEFAULT_LOCALE: SupportedLocale = 'en';
export const LOCALE_STORAGE_KEY = 'stockflow_language';
export const LEGACY_LOCALE_STORAGE_KEY = 'stockflow_locale';

export const I18N_NAMESPACES = [
  'common',
  'navigation',
  'authentication',
  'dashboard',
  'inventory',
  'products',
  'POS',
  'sales',
  'purchases',
  'finance',
  'accounting',
  'humanResources',
  'CRM',
  'manufacturing',
  'compliance',
  'reports',
  'tax',
  'payroll',
  'intelligence',
  'settings',
  'notifications',
  'validation',
  'errors',
] as const;

export const LOCALE_NAMES: Record<SupportedLocale, { short: string; long: string }> = {
  en: { short: 'EN', long: 'English' },
  'am-ET': { short: 'አማ', long: 'አማርኛ' },
};

export function isSupportedLocale(value: unknown): value is SupportedLocale {
  return value === 'en' || value === 'am-ET';
}
