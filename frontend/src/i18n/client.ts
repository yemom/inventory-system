import i18next from 'i18next';
import { initReactI18next } from 'react-i18next';
import { DEFAULT_LOCALE, I18N_NAMESPACES } from './config';
import { dictionaries } from './dictionaries';

if (!i18next.isInitialized) {
  void i18next.use(initReactI18next).init({
    resources: {
      en: dictionaries.en,
      'am-ET': dictionaries['am-ET'],
    },
    lng: DEFAULT_LOCALE,
    fallbackLng: DEFAULT_LOCALE,
    supportedLngs: ['en', 'am-ET'],
    load: 'currentOnly',
    ns: [...I18N_NAMESPACES],
    defaultNS: 'common',
    fallbackNS: [...I18N_NAMESPACES],
    interpolation: {
      escapeValue: false,
      prefix: '{{',
      suffix: '}}',
    },
    returnNull: false,
    returnEmptyString: false,
    saveMissing: process.env.NODE_ENV === 'development',
    missingKeyHandler: (_languages, namespace, key) => {
      if (process.env.NODE_ENV === 'development') {
        console.warn(`[i18n] Missing translation: ${namespace}:${key}`);
      }
    },
  });
}

export default i18next;

export function getFormattingLocale(): string {
  return i18next.resolvedLanguage === 'am-ET'
    ? 'am-ET-u-ca-gregory'
    : 'en-ET-u-ca-gregory';
}
