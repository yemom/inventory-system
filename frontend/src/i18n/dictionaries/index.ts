import type { SupportedLocale } from '../types';
import { en } from './en';
import { amET } from './am-ET';

export const dictionaries = { en, 'am-ET': amET };

export function getDictionary(locale: SupportedLocale) {
  return dictionaries[locale];
}
