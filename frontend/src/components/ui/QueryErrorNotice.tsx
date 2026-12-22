'use client';

import { extractErrorMessage } from '@/lib/api/response';
import { useLocale } from '@/i18n';

interface QueryError {
  resource: string;
  failed: boolean;
  error: unknown;
}

interface QueryErrorNoticeProps {
  errors: QueryError[];
}

export default function QueryErrorNotice({ errors }: QueryErrorNoticeProps) {
  const { t } = useLocale();
  const failedQueries = errors.filter(query => query.failed);
  if (failedQueries.length === 0) return null;

  return (
    <div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">
      <p className="font-medium">{t('common.someDataCouldNotBeLoaded')}</p>
      <ul className="mt-1 list-inside list-disc">
        {failedQueries.map(query => (
          <li key={query.resource}>
            {query.resource}: {extractErrorMessage(query.error)}
          </li>
        ))}
      </ul>
    </div>
  );
}
