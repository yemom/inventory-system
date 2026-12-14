'use client';

import { LOCALE_NAMES, isSupportedLocale, type SupportedLocale, useLocale } from '@/i18n';

export default function LanguageSelector({ className = '' }: { className?: string }) {
  const { locale, setLocale, t } = useLocale();

  return (
    <label className={`flex items-center ${className}`}>
      <span className="sr-only">{t('settings.language')}</span>
      <select
        aria-label={t('settings.language')}
        value={locale}
        onChange={event => {
          if (isSupportedLocale(event.target.value)) setLocale(event.target.value as SupportedLocale);
        }}
        className="h-9 max-w-36 rounded-md border border-gray-200 bg-white px-2 text-sm font-medium text-gray-700 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100"
      >
        <option value="en">{LOCALE_NAMES.en.long}</option>
        <option value="am-ET">{LOCALE_NAMES['am-ET'].long}</option>
      </select>
    </label>
  );
}
