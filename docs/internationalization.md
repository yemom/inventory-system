# StockFlow internationalization

StockFlow supports:

- English (`en`)
- Amharic Ethiopia (`am-ET`)

English is the default. A single `i18next` instance is connected to React with
`react-i18next`; authentication, branch selection, permissions, and API
contracts remain independent of language preference.

## Architecture

- `frontend/src/i18n/client.ts` initializes i18next once and registers the
  supported languages and namespaces.
- `frontend/src/i18n/config.ts` defines supported locales and persistence.
- `frontend/src/i18n/LocaleProvider.tsx` supplies the React provider, language
  preference, translation hook, and presentation formatting.
- `frontend/src/i18n/dictionaries/en.ts` is the English reference dictionary.
- `frontend/src/i18n/dictionaries/am-ET.ts` contains Amharic translations.
- Components can use `react-i18next`'s `useTranslation()` or the compatibility
  `useLocale()` API. Namespaced keys are written as `namespace.key` when using
  `useLocale()`.

The language preference is stored separately under `stockflow_language` in
`localStorage`; the provider reads the legacy `stockflow_locale` key when
present. Invalid values fall back to English. The preference is browser-local
and is preserved through logout. Changing locale updates
`document.documentElement.lang` and keeps `dir="ltr"`.

## Adding translations

Add the key to both dictionaries. Keep namespace names consistent and use
i18next `{{parameter}}` interpolation. For pluralizable keys, add locale plural
forms such as `_one` and `_other` and pass `count`. Example:

```tsx
const { t } = useLocale();
t('validation.minimumQuantity', { min: 5 });
```

Missing Amharic keys fall back to English. Missing keys are logged in
development; unknown keys render an empty string rather than exposing a key
identifier. Add approved Amharic text for all new user-facing content.

## Terminology

Use the following terms consistently in Amharic resources:

| English | Amharic |
|---|---|
| Dashboard | ዳሽቦርድ |
| Inventory | የእቃ አስተዳደር |
| Products | ምርቶች |
| Sales | ሽያጭ |
| Purchases | ግዢ |
| Customers | ደንበኞች |
| Suppliers | አቅራቢዎች |
| Warehouse | መጋዘን |
| Payments | ክፍያዎች |
| Expenses | ወጪዎች |
| Reports | ሪፖርቶች |
| Settings | ቅንብሮች |

## Formatting

Use the locale provider formatting methods rather than converting business
data:

```tsx
const { formatDate, formatNumber, formatCurrency } = useLocale();
```

Dates remain Gregorian and backend ISO/API formats are unchanged. Currency
values remain ETB and are only formatted for presentation. Browser locale
support is provided by `Intl`; English uses `en-ET` formatting and Amharic uses
`am-ET` with the Gregorian calendar explicitly selected. Numeric amounts,
currency codes, stored timestamps, and API payloads are not converted.

## Ethiopic font

The UI's font stack prefers `Noto Sans Ethiopic`, then system Ethiopic-capable
fonts. A font binary is not currently bundled, so verify Noto Sans Ethiopic or
an equivalent font is installed or supplied by the deployment. Amharic remains
left-to-right.

## Testing

Run from `frontend`:

```powershell
npm run type-check
npm run lint
npm test -- --runInBand
npm run build
npm run test:e2e:chrome -- --workers=1
```

The i18n unit suite covers defaults, runtime switching, persistence,
restoration, invalid values, fallback, interpolation, plural forms, enum
labels, and presentation formatting. The Chrome E2E suite includes a language
switching and persistence flow across dashboard, products, settings, refresh,
logout, and login. Translation completeness is partial: some routes,
explanatory text, form schemas, chart labels, and backend error messages still
contain English. Do not treat the feature as a fully translated ERP until those
surfaces have been audited and translated.
