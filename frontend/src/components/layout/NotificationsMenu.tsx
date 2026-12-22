'use client';

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import {
  AlertTriangle,
  Bell,
  CheckCheck,
  DollarSign,
  Factory,
  Package,
  RefreshCw,
  ShieldCheck,
  ShoppingCart,
  Truck,
  Users,
  Wallet,
} from 'lucide-react';
import { useAuth } from '@/lib/auth/AuthProvider';
import { BRANCH_CHANGED_EVENT } from '@/lib/api/apiClient';
import { notificationsApi, type NotificationItem } from '@/lib/api/notificationsApi';
import { getDisplayLabel, useLocale } from '@/i18n';

function readStorageKey(userId: number | string | undefined) {
  return `stockflow_notifications_read_${userId ?? 'anon'}`;
}

function loadReadIds(userId: number | string | undefined): Set<string> {
  if (typeof window === 'undefined') return new Set();
  try {
    const raw = localStorage.getItem(readStorageKey(userId));
    if (!raw) return new Set();
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? new Set(parsed.map(String)) : new Set();
  } catch {
    return new Set();
  }
}

function saveReadIds(userId: number | string | undefined, ids: Set<string>) {
  if (typeof window === 'undefined') return;
  try {
    // Keep the stored list bounded to avoid unbounded localStorage growth.
    const trimmed = [...ids].slice(-200);
    localStorage.setItem(readStorageKey(userId), JSON.stringify(trimmed));
  } catch {
    // Ignore storage quota errors.
  }
}

function categoryIcon(category: string) {
  switch (category) {
    case 'APPROVAL':
      return <ShieldCheck size={15} className="text-amber-600 dark:text-amber-400" />;
    case 'INVENTORY':
      return <Package size={15} className="text-red-600 dark:text-red-400" />;
    case 'FINANCE':
      return <DollarSign size={15} className="text-blue-600 dark:text-blue-400" />;
    case 'SALES':
      return <ShoppingCart size={15} className="text-orange-600 dark:text-orange-400" />;
    case 'PURCHASES':
      return <Truck size={15} className="text-indigo-600 dark:text-indigo-400" />;
    case 'HR':
      return <Users size={15} className="text-emerald-600 dark:text-emerald-400" />;
    case 'PAYROLL':
      return <Wallet size={15} className="text-cyan-600 dark:text-cyan-400" />;
    case 'MANUFACTURING':
      return <Factory size={15} className="text-purple-600 dark:text-purple-400" />;
    default:
      return <AlertTriangle size={15} className="text-gray-500 dark:text-gray-400" />;
  }
}

function severityDotClass(severity: string) {
  if (severity === 'CRITICAL') return 'bg-red-500';
  if (severity === 'WARNING') return 'bg-amber-500';
  return 'bg-blue-500';
}

export default function NotificationsMenu() {
  const { user } = useAuth();
  const { t, formatDate } = useLocale();
  const router = useRouter();
  const containerRef = useRef<HTMLDivElement>(null);

  const [open, setOpen] = useState(false);
  const [readIds, setReadIds] = useState<Set<string>>(() => new Set());
  const [readyToPoll, setReadyToPoll] = useState(false);

  useEffect(() => {
    setReadIds(loadReadIds(user?.id));
  }, [user?.id]);

  // Defer initial background polling slightly so it does not compete with
  // above-the-fold page hydration and LCP fetches.
  useEffect(() => {
    if (!user) return;
    const timer = window.setTimeout(() => setReadyToPoll(true), 1200);
    return () => window.clearTimeout(timer);
  }, [user]);

  const query = useQuery({
    queryKey: ['notifications', user?.id, user?.role],
    queryFn: notificationsApi.list,
    enabled: Boolean(user) && (readyToPoll || open),
    refetchInterval: 60_000,
    staleTime: 60_000,
    retry: 1,
  });

  // Refresh notifications when the active branch changes.
  useEffect(() => {
    const onBranchChange = () => {
      void query.refetch();
    };
    window.addEventListener(BRANCH_CHANGED_EVENT, onBranchChange);
    return () => window.removeEventListener(BRANCH_CHANGED_EVENT, onBranchChange);
  }, [query]);

  // Close dropdown on click outside or Escape.
  useEffect(() => {
    if (!open) return;
    const onMouseDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', onMouseDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onMouseDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const items = query.data?.items ?? [];

  const unreadCount = useMemo(
    () => items.filter((item) => !readIds.has(item.id)).length,
    [items, readIds],
  );

  const markRead = useCallback(
    (id: string) => {
      setReadIds((prev) => {
        if (prev.has(id)) return prev;
        const next = new Set(prev);
        next.add(id);
        saveReadIds(user?.id, next);
        return next;
      });
    },
    [user?.id],
  );

  const markAllRead = useCallback(() => {
    setReadIds((prev) => {
      const next = new Set(prev);
      for (const item of items) next.add(item.id);
      saveReadIds(user?.id, next);
      return next;
    });
  }, [items, user?.id]);

  const handleToggle = () => {
    const next = !open;
    setOpen(next);
    if (next) {
      void query.refetch();
    }
  };

  const handleItemClick = (item: NotificationItem) => {
    markRead(item.id);
    setOpen(false);
    if (item.href) {
      router.push(item.href);
    }
  };

  const resolveTitle = (item: NotificationItem) => {
    if (item.titleKey) {
      const translated = t(item.titleKey, item.params);
      if (translated) return translated;
    }
    return item.title;
  };

  const resolveMessage = (item: NotificationItem) => {
    if (item.messageKey) {
      const translated = t(item.messageKey, item.params);
      if (translated) return translated;
    }
    return item.message;
  };

  const badgeLabel = unreadCount > 99 ? '99+' : String(unreadCount);

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={handleToggle}
        aria-label={
          unreadCount > 0
            ? t('notifications.unreadAria', { count: unreadCount })
            : t('notifications.title')
        }
        aria-expanded={open}
        aria-haspopup="menu"
        title={t('notifications.title')}
        data-testid="notifications-button"
        className="relative p-2 rounded-lg text-gray-600 dark:text-gray-300 hover:text-gray-900 dark:hover:text-white hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
      >
        <Bell size={17} />
        {unreadCount > 0 && (
          <span
            data-testid="notifications-badge"
            className="absolute -top-0.5 -right-0.5 min-w-[18px] h-[18px] px-1 rounded-full bg-red-600 text-white text-[10px] font-bold leading-[18px] text-center ring-2 ring-white dark:ring-gray-800"
          >
            {badgeLabel}
          </span>
        )}
      </button>

      {open && (
        <div
          role="menu"
          aria-label={t('notifications.title')}
          data-testid="notifications-panel"
          className="absolute right-0 mt-2 w-80 sm:w-96 rounded-xl border border-gray-200 dark:border-gray-700 bg-white dark:bg-gray-800 shadow-xl z-50 overflow-hidden"
        >
          {/* Header */}
          <div className="flex items-center justify-between gap-2 px-4 py-3 border-b border-gray-200 dark:border-gray-700 bg-gray-50/80 dark:bg-gray-900/50">
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <h3 className="text-sm font-semibold text-gray-900 dark:text-gray-100">
                  {t('notifications.title')}
                </h3>
                {unreadCount > 0 && (
                  <span className="inline-flex items-center rounded-full bg-red-100 dark:bg-red-900/40 px-2 py-0.5 text-[11px] font-semibold text-red-700 dark:text-red-300">
                    {badgeLabel}
                  </span>
                )}
              </div>
              {user?.role && (
                <p className="text-[11px] text-gray-500 dark:text-gray-400 truncate">
                  {t('notifications.forRole', { role: getDisplayLabel(user.role, t) })}
                </p>
              )}
            </div>
            <div className="flex items-center gap-1 shrink-0">
              {unreadCount > 0 && (
                <button
                  type="button"
                  onClick={markAllRead}
                  title={t('notifications.markAllRead')}
                  className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[11px] font-medium text-blue-600 dark:text-blue-400 hover:bg-blue-50 dark:hover:bg-blue-900/30 transition-colors"
                >
                  <CheckCheck size={13} />
                  <span className="hidden sm:inline">{t('notifications.markAllRead')}</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => void query.refetch()}
                disabled={query.isFetching}
                title={t('common.refresh')}
                aria-label={t('common.refresh')}
                className="p-1.5 rounded-md text-gray-500 hover:text-gray-800 dark:hover:text-gray-200 hover:bg-gray-200/60 dark:hover:bg-gray-700 transition-colors disabled:opacity-50"
              >
                <RefreshCw size={13} className={query.isFetching ? 'animate-spin' : ''} />
              </button>
            </div>
          </div>

          {/* Body */}
          <div className="max-h-96 overflow-y-auto divide-y divide-gray-100 dark:divide-gray-700/70">
            {query.isLoading && (
              <div className="px-4 py-8 text-center text-xs text-gray-500 dark:text-gray-400">
                {t('notifications.loading')}
              </div>
            )}

            {query.isError && !query.isLoading && (
              <div className="px-4 py-6 text-center space-y-2">
                <p className="text-xs text-red-600 dark:text-red-400">
                  {t('notifications.loadError')}
                </p>
                <button
                  type="button"
                  onClick={() => void query.refetch()}
                  className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline"
                >
                  {t('common.tryAgain')}
                </button>
              </div>
            )}

            {!query.isLoading && !query.isError && items.length === 0 && (
              <div className="px-4 py-8 text-center space-y-1">
                <p className="text-sm font-medium text-gray-700 dark:text-gray-200">
                  {t('notifications.emptyTitle')}
                </p>
                <p className="text-xs text-gray-500 dark:text-gray-400">
                  {t('notifications.emptyBody')}
                </p>
              </div>
            )}

            {!query.isLoading &&
              !query.isError &&
              items.map((item) => {
                const isRead = readIds.has(item.id);
                return (
                  <button
                    key={item.id}
                    type="button"
                    role="menuitem"
                    onClick={() => handleItemClick(item)}
                    className={`w-full text-left px-4 py-3 flex items-start gap-3 transition-colors hover:bg-gray-50 dark:hover:bg-gray-700/50 ${
                      isRead ? 'opacity-70' : 'bg-blue-50/30 dark:bg-blue-950/20'
                    }`}
                  >
                    <div className="mt-0.5 shrink-0 w-7 h-7 rounded-lg bg-gray-100 dark:bg-gray-700 flex items-center justify-center">
                      {categoryIcon(item.category)}
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-start justify-between gap-2">
                        <p className="text-xs font-semibold text-gray-900 dark:text-gray-100 leading-snug">
                          {resolveTitle(item)}
                        </p>
                        {!isRead && (
                          <span
                            className={`mt-1 shrink-0 w-2 h-2 rounded-full ${severityDotClass(item.severity)}`}
                          />
                        )}
                      </div>
                      <p className="mt-0.5 text-xs text-gray-600 dark:text-gray-300 leading-snug">
                        {resolveMessage(item)}
                      </p>
                      {item.createdAt && (
                        <p className="mt-1 text-[10px] text-gray-400 dark:text-gray-500">
                          {formatDate(item.createdAt, { dateStyle: 'medium', timeStyle: 'short' })}
                        </p>
                      )}
                    </div>
                  </button>
                );
              })}
          </div>
        </div>
      )}
    </div>
  );
}
