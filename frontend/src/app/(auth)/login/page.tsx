'use client';
import React, { useEffect, useState } from 'react';
import { useAuth } from '@/lib/auth/AuthProvider';
import { toApiError, describeFailure } from '@/lib/api/apiErrors';
import { getApiBaseUrl } from '@/lib/api/apiClient';
import { extractBackendMessage } from '@/lib/auth/authErrors';
import { Eye, EyeOff, Package, Lock, User, AlertCircle, ArrowRight, BarChart3 } from 'lucide-react';
import Link from 'next/link';
import { useLocale } from '@/i18n';
import LanguageSelector from '@/components/layout/LanguageSelector';

export default function LoginPage() {
  const { login } = useAuth();
  const { t } = useLocale();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<{ username?: boolean; password?: boolean }>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [serverError, setServerError] = useState('');
  const [slowWarmup, setSlowWarmup] = useState(false);

  // Wake cold-scaled API instances once the browser is idle so initial paint
  // and LCP hydration are never delayed by background warmup traffic.
  useEffect(() => {
    if (typeof window === 'undefined' || typeof fetch !== 'function') return;
    let cancelled = false;
    const controller = new AbortController();
    const runWarmup = () => {
      if (cancelled) return;
      try {
        const apiBase = getApiBaseUrl();
        if (!apiBase) return;
        const healthUrl = `${apiBase.replace(/\/api\/v1\/?$/, '')}/actuator/health`;
        void fetch(healthUrl, {
          method: 'GET',
          mode: 'cors',
          cache: 'no-store',
          signal: controller.signal,
        }).catch(() => {
          // Best-effort warm-up only; real connectivity errors are surfaced on Sign In.
        });
      } catch {
        // Ignore invalid API base resolution during warmup.
      }
    };

    const idleWindow = window as Window & {
      requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => number;
      cancelIdleCallback?: (id: number) => void;
    };
    const timerId = window.setTimeout(() => {
      if (typeof idleWindow.requestIdleCallback === 'function') {
        idleWindow.requestIdleCallback(runWarmup, { timeout: 2000 });
      } else {
        runWarmup();
      }
    }, 1500);

    return () => {
      cancelled = true;
      window.clearTimeout(timerId);
      controller.abort();
    };
  }, []);

  useEffect(() => {
    if (!isSubmitting) {
      setSlowWarmup(false);
      return;
    }
    const timer = window.setTimeout(() => setSlowWarmup(true), 4000);
    return () => window.clearTimeout(timer);
  }, [isSubmitting]);

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = {
      username: username.trim().length === 0,
      password: password.length === 0,
    };
    setErrors(nextErrors);
    if (nextErrors.username || nextErrors.password) {
      return;
    }

    setServerError('');
    setIsSubmitting(true);
    try {
      await login(username, password);
    } catch (err) {
      // A transport failure means the API never answered, so saying
      // "invalid credentials" would send the user down the wrong path.
      //
      // `describeFailure` decides the wording rather than this page. It used to
      // collapse every network failure into the CORS explanation, which is how a
      // login that merely timed out while the backend was booting reported a
      // misconfigured origin — a plausible-sounding cause, and the wrong one.
      // A timeout and an unreachable host need different advice, so the choice
      // lives in one place.
      const normalized = toApiError(err);
      setServerError(
        normalized.isNetworkError
          ? describeFailure(err, getApiBaseUrl())
          : extractBackendMessage(err) ?? t('authentication.invalidCredentials')
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen flex">
      <div className="absolute right-4 top-4 z-20">
        <LanguageSelector />
      </div>
      {/* Left panel – brand / illustration */}
      <div className="hidden lg:flex lg:w-1/2 bg-gradient-to-br from-blue-600 via-blue-700 to-indigo-800 flex-col items-center justify-center p-12 relative overflow-hidden">
        {/* Decorative circles */}
        <div className="absolute top-0 left-0 w-72 h-72 bg-white/5 rounded-full -translate-x-1/2 -translate-y-1/2" />
        <div className="absolute bottom-0 right-0 w-96 h-96 bg-white/5 rounded-full translate-x-1/3 translate-y-1/3" />
        <div className="absolute top-1/2 right-0 w-40 h-40 bg-blue-500/30 rounded-full translate-x-1/2 -translate-y-1/2" />

        <div className="relative z-10 text-center max-w-md">
          {/* Logo */}
          <div className="flex items-center justify-center gap-3 mb-10">
            <div className="w-14 h-14 bg-white/20 backdrop-blur-sm rounded-2xl flex items-center justify-center">
              <Package className="text-white" size={30} />
            </div>
            <span className="text-white text-3xl font-bold tracking-tight">StockFlow</span>
          </div>

          {/* Capability cards */}
          {/*
            These previously showed invented metrics ("12,400+ products",
            "99.9% uptime", "8 stores"). They looked like live figures but were
            literals in the JSX, which is both mock data and false advertising to
            anyone evaluating the product. Real totals are only knowable after
            authentication, so this lists capabilities instead of numbers.
          */}
          <div className="grid grid-cols-2 gap-4 mb-10">
            {[
              { labelKey: 'navigation.products', valueKey: 'authentication.cardProductsValue' },
              { labelKey: 'navigation.sales', valueKey: 'authentication.cardSalesValue' },
              { labelKey: 'navigation.purchases', valueKey: 'authentication.cardPurchasesValue' },
              { labelKey: 'navigation.reports', valueKey: 'authentication.cardReportsValue' },
            ].map(item => (
              <div key={item.labelKey} className="bg-white/10 backdrop-blur-sm rounded-xl p-4 text-left">
                <p className="text-blue-100 text-xs font-medium mb-1">{t(item.labelKey)}</p>
                <p className="text-white text-lg font-bold leading-tight">{t(item.valueKey)}</p>
              </div>
            ))}
          </div>

          <h2 className="text-white text-2xl font-bold mb-3">
            {t('authentication.loginHeadline')}
          </h2>
          <p className="text-blue-100 text-sm leading-relaxed">
            {t('authentication.loginDescription')}
          </p>

          {/* Bottom chart icon */}
          <div className="mt-10 flex items-center justify-center gap-2 text-blue-200 text-sm">
            <BarChart3 size={16} />
            <span>{t('authentication.realtimeBi')}</span>
          </div>
        </div>
      </div>

      {/* Right panel – login form */}
      <div className="flex-1 flex items-center justify-center p-6 bg-gray-50 dark:bg-gray-900">
        <div className="w-full max-w-md">
          {/* Mobile logo */}
          <div className="flex items-center justify-center gap-2 mb-8 lg:hidden">
            <div className="w-10 h-10 bg-blue-600 rounded-xl flex items-center justify-center">
              <Package className="text-white" size={22} />
            </div>
            <span className="text-gray-900 dark:text-white text-2xl font-bold">StockFlow</span>
          </div>

          <div className="bg-white dark:bg-gray-800 rounded-2xl shadow-xl p-8">
            <div className="mb-8">
              <h1 className="text-2xl font-bold text-gray-900 dark:text-white mb-1">{t('authentication.welcomeBack')}</h1>
                  <p className="text-gray-500 dark:text-gray-500 text-sm">{t('authentication.signInContinue')}</p>
            </div>

            {/* Server error alert */}
            {serverError && (
              <div className="mb-5 flex items-start gap-3 p-3.5 bg-red-50 dark:bg-red-900/20 border border-red-200 dark:border-red-800 rounded-xl">
                <AlertCircle size={18} className="text-red-600 dark:text-red-400 shrink-0 mt-0.5" />
                <p className="text-red-700 dark:text-red-400 text-sm">{serverError}</p>
              </div>
            )}

            <form onSubmit={onSubmit} className="space-y-5" noValidate>
              {/* Username field */}
              <div>
                <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1.5" htmlFor="username">
                  {t('authentication.emailOrUsername')}
                </label>
                <div className="relative">
                  <span className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-500">
                    <User size={17} />
                  </span>
                  <input
                    id="username"
                    name="username"
                    type="text"
                    autoComplete="username"
                    placeholder={t('authentication.usernamePlaceholder')}
                    value={username}
                    onChange={(event) => {
                      setUsername(event.target.value);
                      if (errors.username) {
                        setErrors((prev) => ({ ...prev, username: false }));
                      }
                    }}
                    className={`w-full pl-10 pr-4 py-2.5 rounded-xl border text-sm text-gray-900 dark:text-gray-100 bg-gray-50 dark:bg-gray-700 placeholder-gray-400 transition focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent ${errors.username ? 'border-red-400' : 'border-gray-200 dark:border-gray-600'}`}
                  />
                </div>
                {errors.username && (
                  <p className="mt-1.5 text-xs text-red-600 dark:text-red-400">{t('authentication.usernameRequired')}</p>
                )}
              </div>

              {/* Password field */}
              <div>
                <label className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1.5" htmlFor="password">
                  {t('authentication.password')}
                </label>
                <div className="relative">
                  <span className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-500">
                    <Lock size={17} />
                  </span>
                  <input
                    id="password"
                    name="password"
                    type={showPassword ? 'text' : 'password'}
                    autoComplete="current-password"
                    placeholder={t('authentication.passwordPlaceholder')}
                    value={password}
                    onChange={(event) => {
                      setPassword(event.target.value);
                      if (errors.password) {
                        setErrors((prev) => ({ ...prev, password: false }));
                      }
                    }}
                    className={`w-full pl-10 pr-11 py-2.5 rounded-xl border text-sm text-gray-900 dark:text-gray-100 bg-gray-50 dark:bg-gray-700 placeholder-gray-400 transition focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent ${errors.password ? 'border-red-400' : 'border-gray-200 dark:border-gray-600'}`}
                  />
                  <button
                    type="button"
                    aria-label={showPassword ? t('authentication.hidePassword') : t('authentication.showPassword')}
                    onClick={() => setShowPassword(v => !v)}
                    className="absolute right-3.5 top-1/2 -translate-y-1/2 text-gray-500 hover:text-gray-600 dark:hover:text-gray-300 px-2 py-1 rounded"
                  >
                    {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                  </button>
                </div>
                {errors.password && (
                  <p className="mt-1.5 text-xs text-red-600 dark:text-red-400">{t('authentication.passwordRequired')}</p>
                )}
              </div>

              {/*
                No self-service password-reset endpoint exists yet, so the
                previous "Forgot password?" link was a guaranteed 404.
                Password resets are performed by an administrator from
                Staff Management. Add the link back together with the API.
              */}

              {/* Submit button */}
              <button
                type="submit"
                disabled={isSubmitting}
                className="w-full flex items-center justify-center gap-2 py-2.5 px-4 bg-blue-600 hover:bg-blue-700 disabled:opacity-60 disabled:cursor-not-allowed text-white font-semibold rounded-xl transition-colors text-sm shadow-sm"
              >
                {isSubmitting ? (
                  <>
                    <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24" fill="none">
                      <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
                      <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v8z" />
                    </svg>
                    {t('authentication.signingIn')}
                  </>
                ) : (
                  <>{t('authentication.signIn')} <ArrowRight size={16} /></>
                )}
              </button>
              {isSubmitting && slowWarmup && (
                <p className="text-center text-xs text-gray-500 dark:text-gray-500">
                  {t('authentication.backendWarmup')}
                </p>
              )}
            </form>


            <p className="mt-6 text-center text-sm text-gray-500 dark:text-gray-500">
              {t('authentication.noAccount')}{' '}
              <Link href="/signup" className="text-blue-600 hover:text-blue-700 dark:text-blue-400 font-semibold">
                {t('authentication.createAccountLink')}
              </Link>
            </p>
          </div>

          <p className="mt-6 text-center text-xs text-gray-500 dark:text-gray-600">
            {t('authentication.copyright', { year: new Date().getFullYear() })}
          </p>
        </div>
      </div>
    </div>
  );
}

