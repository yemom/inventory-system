export type SupportedLocale = 'en' | 'am-ET';

export type TranslationParams = Record<string, string | number>;

export type Dictionary = {
  common: Record<string, string>;
  navigation: Record<string, string>;
  authentication: Record<string, string>;
  dashboard: Record<string, string>;
  inventory: Record<string, string>;
  products: Record<string, string>;
  POS: Record<string, string>;
  sales: Record<string, string>;
  purchases: Record<string, string>;
  finance: Record<string, string>;
  accounting: Record<string, string>;
  humanResources: Record<string, string>;
  CRM: Record<string, string>;
  manufacturing: Record<string, string>;
  compliance: Record<string, string>;
  reports: Record<string, string>;
  tax: Record<string, string>;
  payroll: Record<string, string>;
  intelligence: Record<string, string>;
  settings: Record<string, string>;
  notifications: Record<string, string>;
  validation: Record<string, string>;
  errors: Record<string, string>;
};
