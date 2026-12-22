import type { Dictionary, SupportedLocale } from '../types';
import { en } from './en';

const loadedDictionaries: Partial<Record<SupportedLocale, Dictionary>> = {
  en,
};

export const dictionaries: { en: Dictionary; 'am-ET'?: Dictionary } = { en };

export async function loadDictionary(locale: SupportedLocale): Promise<Dictionary> {
  const existing = loadedDictionaries[locale];
  if (existing) return existing;

  if (locale === 'am-ET') {
    const mod = await import('./am-ET');
    loadedDictionaries['am-ET'] = mod.amET;
    dictionaries['am-ET'] = mod.amET;
    return mod.amET;
  }

  return en;
}

export function getDictionary(locale: SupportedLocale): Dictionary {
  return loadedDictionaries[locale] ?? en;
}
