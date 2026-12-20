'use client';
import { useLocale } from '@/i18n';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import {
  AlertTriangle,
  Bot,
  ExternalLink,
  History,
  Lock,
  LogOut,
  MessageCircle,
  Plus,
  ShieldCheck,
  Trash2,
  X,
} from 'lucide-react';
import { useAuth, LOGOUT_EVENT } from '@/lib/auth/AuthProvider';
import { SESSION_EXPIRED_EVENT } from '@/lib/api/apiClient';
import {
  chatbotApi,
  ChatConversationSummary,
  clearCustomerSession,
  CustomerChatError,
  customerChatbotApi,
  loadCustomerSession,
  saveCustomerSession,
  StoredCustomerSession,
} from '@/lib/api/chatbotApi';
import ChatThread, { ChatMessage } from '@/components/chat/ChatThread';
import Badge from '@/components/ui/Badge';
import { useToast } from '@/components/ui/ToastProvider';
import {
  CUSTOMER_SUGGESTIONS,
  getRoleChatProfile,
  PERIODS,
  PeriodKey,
  periodRange,
  resolveChatbotMode,
  staffSuggestionsFor,
} from '@/lib/chatbot/roleConfig';

const COMPACT_PERIOD_KEYS: Record<PeriodKey, string> = {
  today: 'intelligence.periodTodayShort',
  week: 'intelligence.period7dShort',
  month: 'intelligence.periodMonthShort',
  lastMonth: 'intelligence.periodLastMonthShort',
  all: 'common.all',
};

/**
 * Floating chatbot launcher and role-aware drawer mounted on every page.
 *
 * <p>When clicked, it automatically opens the right chatbot for the caller:
 * - Signed-in staff with {@code AI_ASSISTANT_USE} get the Staff AI Assistant
 *   scoped to their role and permissions.
 * - Signed-in staff without {@code AI_ASSISTANT_USE} (e.g. Cashier, Inventory
 *   Staff) get a role-specific panel with permitted workflow shortcuts and an
 *   optional Customer Support mode for assisting shoppers.
 * - Signed-out visitors get the Customer Support assistant.
 */
export interface ChatbotWidgetProps {
  initialOpen?: boolean;
}

export default function ChatbotWidget({ initialOpen = false }: ChatbotWidgetProps = {}) {
  const { t } = useLocale();
  const { user, isLoading: authLoading, hasPermission } = useAuth();
  const pathname = usePathname();
  const [open, setOpen] = useState(initialOpen);
  const [fallbackActorKey, setFallbackActorKey] = useState<string | null>(null);

  const actorKey = user ? `staff:${user.id}:${user.role}` : 'public';
  const customerFallbackMode = fallbackActorKey === actorKey;
  const baseMode = resolveChatbotMode(user, hasPermission);
  const activeMode =
    baseMode === 'restricted' && customerFallbackMode ? 'customer' : baseMode;

  const profile = useMemo(
    () => getRoleChatProfile(user, hasPermission),
    [user, hasPermission],
  );

  useEffect(() => {
    const reset = () => setFallbackActorKey(null);
    window.addEventListener(LOGOUT_EVENT, reset);
    window.addEventListener(SESSION_EXPIRED_EVENT, reset);
    return () => {
      window.removeEventListener(LOGOUT_EVENT, reset);
      window.removeEventListener(SESSION_EXPIRED_EVENT, reset);
    };
  }, []);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open]);

  const fullPageHref = activeMode === 'customer' ? '/support' : '/assistant';
  const showFullPageLink =
    pathname !== fullPageHref &&
    (activeMode === 'customer' || activeMode === 'staff');

  return (
    <>
      {open && (
        <section
          role="dialog"
          aria-label={profile.title}
          className="fixed bottom-24 right-5 z-40 flex h-[min(37rem,calc(100vh-7.5rem))] w-[calc(100vw-2.5rem)] max-w-md flex-col overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-2xl dark:border-gray-700 dark:bg-gray-800"
        >
          {/* ── Header ─────────────────────────────────────────────────── */}
          <header className="flex items-start justify-between gap-2 border-b border-gray-200 bg-gray-50/80 px-4 py-3 dark:border-gray-700 dark:bg-gray-900/60">
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center gap-2">
                <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-blue-600 text-white">
                  <Bot size={16} />
                </span>
                <h2 className="truncate text-sm font-semibold text-gray-900 dark:text-gray-100">
                  {activeMode === 'customer' && user
                    ? t('intelligence.customerSupportChat')
                    : profile.title}
                </h2>
                <Badge variant={profile.badgeVariant}>
                  {activeMode === 'customer' && !user
                    ? t('intelligence.customerSupport')
                    : profile.badgeLabel}
                </Badge>
              </div>
              <p className="mt-1 line-clamp-2 text-xs text-gray-500 dark:text-gray-500">
                {activeMode === 'customer' && user
                  ? t('intelligence.helpingCustomerLookup')
                  : profile.subtitle}
              </p>
            </div>
            <div className="flex shrink-0 items-center gap-1">
              {showFullPageLink && (
                <Link
                  href={fullPageHref}
                  onClick={() => setOpen(false)}
                  title={t('intelligence.openFullPage')}
                  aria-label={t('intelligence.openFullChatbotPage')}
                  className="rounded-lg p-1.5 text-gray-500 hover:bg-gray-200/70 hover:text-gray-700 dark:hover:bg-gray-700 dark:hover:text-gray-200"
                >
                  <ExternalLink size={15} />
                </Link>
              )}
              <button
                type="button"
                onClick={() => setOpen(false)}
                aria-label={t('intelligence.closeChatbot')}
                className="rounded-lg p-1.5 text-gray-500 hover:bg-gray-200/70 hover:text-gray-700 dark:hover:bg-gray-700 dark:hover:text-gray-200"
              >
                <X size={16} />
              </button>
            </div>
          </header>

          {/* ── Body ───────────────────────────────────────────────────── */}
          <div className="flex min-h-0 flex-1 flex-col p-3">
            {authLoading ? (
              <div className="flex flex-1 flex-col items-center justify-center gap-2 text-xs text-gray-500 dark:text-gray-500">
                <div className="h-6 w-6 animate-spin rounded-full border-2 border-blue-600 border-t-transparent" />
                <span>{t('intelligence.checkingYourRole')}</span>
              </div>
            ) : activeMode === 'staff' && user ? (
              <StaffWidgetChat
                key={actorKey}
                userId={user.id}
                role={user.role}
                placeholder={profile.placeholder}
                hasPermission={hasPermission}
              />
            ) : activeMode === 'customer' ? (
              <CustomerWidgetChat
                key={user ? `${actorKey}:customer` : 'public:customer'}
                isStaffVisitor={Boolean(user)}
                onBackToRole={() => setFallbackActorKey(null)}
                onNavigate={() => setOpen(false)}
                currentPath={pathname}
              />
            ) : (
              <RestrictedRolePanel
                profile={profile}
                hasPermission={hasPermission}
                onOpenCustomerSupport={() => setFallbackActorKey(actorKey)}
                onNavigate={() => setOpen(false)}
              />
            )}
          </div>
        </section>
      )}

      {/* ── Floating launcher icon (rendered on every page) ─────────── */}
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        aria-label={open ? t('intelligence.closeChatbot') : t('intelligence.openChatbot')}
        aria-expanded={open}
        title={open ? t('intelligence.closeChatbot') : `${profile.title} (${profile.badgeLabel})`}
        data-testid="chatbot-launcher"
        data-chatbot-role={user?.role ?? 'CUSTOMER'}
        data-chatbot-mode={activeMode}
        className="fixed bottom-5 right-5 z-40 flex h-14 w-14 items-center justify-center rounded-full bg-blue-600 text-white shadow-lg ring-4 ring-blue-600/15 transition-all hover:scale-105 hover:bg-blue-700 focus:outline-none focus:ring-blue-500/40"
      >
        {open ? <X size={24} /> : <MessageCircle size={24} />}
      </button>
    </>
  );
}

interface StaffWidgetChatProps {
  userId: number;
  role: string;
  placeholder: string;
  hasPermission: (permission: string) => boolean;
}

function StaffWidgetChat({
  userId,
  role,
  placeholder,
  hasPermission,
}: StaffWidgetChatProps) {
  const { t } = useLocale();
  const { toast } = useToast();
  const [conversationId, setConversationId] = useState<number | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lastQuestion, setLastQuestion] = useState<string | null>(null);
  const [period, setPeriod] = useState<PeriodKey>('all');
  const [listOpen, setListOpen] = useState(false);

  const range = useMemo(() => periodRange(period), [period]);
  const suggestions = useMemo(
    () => staffSuggestionsFor(hasPermission),
    [hasPermission],
  );

  const conversations = useQuery({
    queryKey: ['chatbot', 'widget', 'conversations', userId, role],
    queryFn: () => chatbotApi.conversations(),
    staleTime: 30 * 1000,
    retry: false,
  });

  const send = useCallback(
    async (question: string) => {
      if (loading) return;
      setLoading(true);
      setError(null);
      setLastQuestion(question);

      const userMessage: ChatMessage = {
        id: `user-${Date.now()}`,
        role: 'user',
        content: question,
      };
      setMessages((previous) => [...previous, userMessage]);

      try {
        const reply = await chatbotApi.ask(
          question,
          conversationId,
          Object.keys(range).length > 0 ? range : undefined,
        );
        if (reply.conversationId != null && conversationId == null) {
          setConversationId(reply.conversationId);
        }
        setMessages((previous) => [
          ...previous,
          {
            id: `assistant-${Date.now()}`,
            role: 'assistant',
            content: reply.text,
            conversationId: reply.conversationId,
            deterministic: reply.deterministic,
            guardIntervened: reply.guardIntervened,
            note: reply.note,
            toolResults: reply.toolResults,
            createdAt: new Date().toISOString(),
          },
        ]);
        void conversations.refetch();
      } catch (e) {
        const status = (e as { response?: { status?: number } })?.response
          ?.status;
        const message =
          (e as { response?: { data?: { message?: string } } })?.response
            ?.data?.message;
        setError(
          status === 403
            ? 'Your role does not have access to the information that answer needs. Ask a manager.'
            : message ??
                'The assistant could not be reached. Check the connection and try again.',
        );
      } finally {
        setLoading(false);
      }
    },
    [loading, conversationId, range, conversations],
  );

  const retry = useCallback(() => {
    if (lastQuestion) void send(lastQuestion);
  }, [lastQuestion, send]);

  const newConversation = useCallback(() => {
    setConversationId(null);
    setMessages([]);
    setError(null);
    setListOpen(false);
  }, []);

  const openConversation = useCallback(
    async (id: number) => {
      setConversationId(id);
      setError(null);
      setListOpen(false);
      try {
        const history = await chatbotApi.history(id);
        setMessages(
          history.map((message) => ({
            id: String(message.id),
            role: message.role,
            content: message.content,
            deterministic: message.deterministic,
            createdAt: message.createdAt,
          })),
        );
      } catch {
        toast('error', 'Could not load this conversation');
      }
    },
    [toast],
  );

  const removeConversation = useCallback(
    async (id: number) => {
      try {
        await chatbotApi.deleteConversation(id);
        void conversations.refetch();
        if (id === conversationId) {
          newConversation();
        }
        toast('success', 'Conversation deleted');
      } catch {
        toast('error', 'Could not delete this conversation');
      }
    },
    [conversationId, conversations, newConversation, toast],
  );

  return (
    <div className="flex min-h-0 flex-1 flex-col gap-2">
      <div className="flex flex-wrap items-center justify-between gap-1.5">
        <div className="flex items-center gap-0.5 rounded-lg border border-gray-200 p-0.5 dark:border-gray-700">
          {PERIODS.map((preset) => (
            <button
              key={preset.key}
              type="button"
              onClick={() => setPeriod(preset.key)}
              aria-pressed={period === preset.key}
              className={`rounded-md px-1.5 py-0.5 text-[11px] ${
                period === preset.key
                  ? 'bg-blue-600 text-white'
                  : 'text-gray-500 hover:bg-gray-50 dark:text-gray-500 dark:hover:bg-gray-700/50'
              }`}
            >
              {t(COMPACT_PERIOD_KEYS[preset.key])}
            </button>
          ))}
        </div>
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => setListOpen((prev) => !prev)}
            aria-label={t('intelligence.toggleConversationHistory')}
            className="inline-flex items-center gap-1 rounded-lg border border-gray-200 px-2 py-1 text-[11px] text-gray-600 hover:bg-gray-50 dark:border-gray-700 dark:text-gray-300 dark:hover:bg-gray-700/50"
          >
            <History size={12} /> {t('compliance.history')} </button>
          <button
            type="button"
            onClick={newConversation}
            className="inline-flex items-center gap-1 rounded-lg bg-blue-600 px-2 py-1 text-[11px] text-white hover:bg-blue-700"
          >
            <Plus size={12} /> {t('intelligence.new')} </button>
        </div>
      </div>

      {listOpen && (
        <aside
          aria-label={t('intelligence.recentConversations')}
          className="max-h-36 overflow-y-auto rounded-lg border border-gray-200 bg-gray-50 p-1.5 dark:border-gray-700 dark:bg-gray-900/50"
        >
          {(conversations.data ?? []).length === 0 ? (
            <p className="px-2 py-1 text-xs text-gray-500">
              {t('intelligence.noConversationsYetAskA')} </p>
          ) : (
            (conversations.data ?? []).map(
              (conversation: ChatConversationSummary) => (
                <div
                  key={conversation.id}
                  className={`flex items-center gap-1 rounded px-2 py-1 text-xs ${
                    conversation.id === conversationId
                      ? 'bg-blue-50 text-blue-700 dark:bg-blue-900/30 dark:text-blue-300'
                      : 'text-gray-600 hover:bg-white dark:text-gray-300 dark:hover:bg-gray-800'
                  }`}
                >
                  <button
                    type="button"
                    onClick={() => void openConversation(conversation.id)}
                    className="min-w-0 flex-1 truncate text-left"
                  >
                    {conversation.title ?? `Conversation ${conversation.id}`}
                  </button>
                  <button
                    type="button"
                    onClick={() => void removeConversation(conversation.id)}
                    aria-label={`Delete conversation ${conversation.id}`}
                    className="rounded p-0.5 text-gray-500 hover:text-red-600"
                  >
                    <Trash2 size={12} />
                  </button>
                </div>
              ),
            )
          )}
        </aside>
      )}

      <div className="min-h-0 flex-1">
        <ChatThread
          messages={messages}
          loading={loading}
          error={error}
          suggestions={suggestions}
          showSuggestions
          onSend={(question) => void send(question)}
          onRetry={retry}
          placeholder={placeholder}
          ariaLabel="Staff assistant"
        />
      </div>
    </div>
  );
}

interface CustomerWidgetChatProps {
  isStaffVisitor: boolean;
  onBackToRole: () => void;
  onNavigate: () => void;
  currentPath: string;
}

function CustomerWidgetChat({
  isStaffVisitor,
  onBackToRole,
  onNavigate,
  currentPath,
}: CustomerWidgetChatProps) {
  const { t } = useLocale();
  const { toast } = useToast();
  const [session, setSession] = useState<StoredCustomerSession | null>(() =>
    loadCustomerSession(),
  );
  const [email, setEmail] = useState('');
  const [orderNumber, setOrderNumber] = useState('');
  const [signingIn, setSigningIn] = useState(false);
  const [signInError, setSignInError] = useState<string | null>(null);

  const [conversationId, setConversationId] = useState<number | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lastQuestion, setLastQuestion] = useState<string | null>(null);
  const [listOpen, setListOpen] = useState(false);
  const [conversations, setConversations] = useState<
    Array<{ id: number; title: string | null }>
  >([]);

  useEffect(() => {
    if (!session) return;
    let active = true;
    customerChatbotApi
      .conversations(session.token)
      .then((rows) => {
        if (active) {
          setConversations(
            rows.map((row) => ({ id: row.id, title: row.title })),
          );
        }
      })
      .catch(() => {
        if (active) setConversations([]);
      });
    return () => {
      active = false;
    };
  }, [session, messages.length]);

  const signIn = useCallback(
    async (event: React.FormEvent) => {
      event.preventDefault();
      if (signingIn) return;
      setSigningIn(true);
      setSignInError(null);
      try {
        const opened = await customerChatbotApi.openSession(
          email,
          orderNumber,
        );
        const stored = saveCustomerSession(opened, email);
        setSession(stored);
        setMessages([]);
        setConversationId(null);
        setConversations([]);
      } catch (e) {
        setSignInError(
          e instanceof Error ? e.message : 'Could not open a session.',
        );
      } finally {
        setSigningIn(false);
      }
    },
    [email, orderNumber, signingIn],
  );

  const signOut = useCallback(() => {
    if (session) {
      void customerChatbotApi.closeSession(session.token);
    }
    clearCustomerSession();
    setSession(null);
    setMessages([]);
    setConversationId(null);
    setConversations([]);
  }, [session]);

  const send = useCallback(
    async (question: string) => {
      if (loading || !session) return;
      setLoading(true);
      setError(null);
      setLastQuestion(question);

      const userMessage: ChatMessage = {
        id: `user-${Date.now()}`,
        role: 'user',
        content: question,
      };
      setMessages((previous) => [...previous, userMessage]);

      try {
        const reply = await customerChatbotApi.ask(
          session.token,
          question,
          conversationId,
        );
        if (reply.conversationId != null && conversationId == null) {
          setConversationId(reply.conversationId);
        }
        setMessages((previous) => [
          ...previous,
          {
            id: `assistant-${Date.now()}`,
            role: 'assistant',
            content: reply.text,
            conversationId: reply.conversationId,
            deterministic: reply.deterministic,
            guardIntervened: reply.guardIntervened,
            note: reply.note,
            toolResults: reply.toolResults,
            createdAt: new Date().toISOString(),
          },
        ]);
      } catch (e) {
        const expired = e instanceof CustomerChatError && e.sessionExpired;
        if (expired) {
          setError(
            'Your session has expired. Sign in again with your email and an order number.',
          );
          signOut();
        } else {
          setError(
            e instanceof Error
              ? e.message
              : 'That question could not be answered. Please try again.',
          );
        }
      } finally {
        setLoading(false);
      }
    },
    [loading, session, conversationId, signOut],
  );

  const retry = useCallback(() => {
    if (lastQuestion) void send(lastQuestion);
  }, [lastQuestion, send]);

  const newConversation = useCallback(() => {
    setConversationId(null);
    setMessages([]);
    setError(null);
    setListOpen(false);
  }, []);

  const openConversation = useCallback(
    async (id: number) => {
      if (!session) return;
      setConversationId(id);
      setError(null);
      setListOpen(false);
      try {
        const history = await customerChatbotApi.history(session.token, id);
        setMessages(
          history.map((message) => ({
            id: String(message.id),
            role: message.role,
            content: message.content,
            deterministic: message.deterministic,
            createdAt: message.createdAt,
          })),
        );
      } catch {
        toast('error', 'Could not load this conversation');
      }
    },
    [session, toast],
  );

  const removeConversation = useCallback(
    async (id: number) => {
      if (!session) return;
      try {
        await customerChatbotApi.deleteConversation(session.token, id);
        setConversations((previous) =>
          previous.filter((row) => row.id !== id),
        );
        if (id === conversationId) {
          newConversation();
        }
        toast('success', 'Conversation deleted');
      } catch {
        toast('error', 'Could not delete this conversation');
      }
    },
    [session, conversationId, newConversation, toast],
  );

  if (!session) {
    return (
      <div className="flex flex-1 flex-col justify-between gap-3 overflow-y-auto">
        <form onSubmit={signIn} className="space-y-3">
          <div className="flex items-start gap-2 rounded-lg bg-blue-50 p-2.5 text-xs text-blue-800 dark:bg-blue-900/20 dark:text-blue-200">
            <ShieldCheck size={15} className="mt-0.5 shrink-0 text-blue-600" />
            <span>
              {t('intelligence.verifyYourOrderUsingThe')} </span>
          </div>

          <div>
            <label
              htmlFor="widget-customer-email"
              className="block text-xs font-medium text-gray-600 dark:text-gray-300"
            >
              {t('common.emailAddress')} </label>
            <input
              id="widget-customer-email"
              type="email"
              required
              autoComplete="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="you@example.com"
              className="mt-1 w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800 focus:outline-none focus:ring-2 focus:ring-blue-500 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-200"
            />
          </div>

          <div>
            <label
              htmlFor="widget-customer-order"
              className="block text-xs font-medium text-gray-600 dark:text-gray-300"
            >
              {t('common.orderNumber')} </label>
            <input
              id="widget-customer-order"
              required
              value={orderNumber}
              onChange={(event) => setOrderNumber(event.target.value)}
              placeholder={t('common.so000123')}
              className="mt-1 w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800 focus:outline-none focus:ring-2 focus:ring-blue-500 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-200"
            />
          </div>

          {signInError && (
            <p
              role="alert"
              className="rounded-lg bg-red-50 p-2 text-xs text-red-700 dark:bg-red-900/20 dark:text-red-400"
            >
              {signInError}
            </p>
          )}

          <button
            type="submit"
            disabled={
              signingIn ||
              email.trim().length === 0 ||
              orderNumber.trim().length === 0
            }
            className="w-full rounded-lg bg-blue-600 px-3 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-40"
          >
            {signingIn ? 'Checking…' : 'Start support chat'}
          </button>
        </form>

        <div className="flex items-center justify-between border-t border-gray-200 pt-2.5 text-xs text-gray-500 dark:border-gray-700 dark:text-gray-500">
          {isStaffVisitor ? (
            <button
              type="button"
              onClick={onBackToRole}
              className="text-blue-600 hover:underline dark:text-blue-400"
            >
              {t('intelligence.backToRoleView')} </button>
          ) : currentPath !== '/login' ? (
            <Link
              href="/login"
              onClick={onNavigate}
              className="text-blue-600 hover:underline dark:text-blue-400"
            >
              {t('intelligence.staffSignIn')} </Link>
          ) : (
            <span>{t('intelligence.publicCustomerSupport')}</span>
          )}
          {currentPath !== '/support' && (
            <Link
              href="/support"
              onClick={onNavigate}
              className="hover:underline"
            >
              {t('intelligence.openFullSupportPage')} </Link>
          )}
        </div>
      </div>
    );
  }

  return (
    <div className="flex min-h-0 flex-1 flex-col gap-2">
      <div className="flex flex-wrap items-center justify-between gap-1.5 text-xs">
        <span className="truncate text-gray-500 dark:text-gray-500">
          {session.customerName}
        </span>
        <div className="flex items-center gap-1">
          {isStaffVisitor && (
            <button
              type="button"
              onClick={onBackToRole}
              className="rounded-lg border border-gray-200 px-2 py-1 text-[11px] text-gray-600 hover:bg-gray-50 dark:border-gray-700 dark:text-gray-300"
            >
              {t('intelligence.roleView')} </button>
          )}
          <button
            type="button"
            onClick={() => setListOpen((prev) => !prev)}
            className="inline-flex items-center gap-1 rounded-lg border border-gray-200 px-2 py-1 text-[11px] text-gray-600 hover:bg-gray-50 dark:border-gray-700 dark:text-gray-300"
          >
            <History size={12} /> ({conversations.length})
          </button>
          <button
            type="button"
            onClick={newConversation}
            className="inline-flex items-center gap-1 rounded-lg bg-blue-600 px-2 py-1 text-[11px] text-white hover:bg-blue-700"
          >
            <Plus size={12} /> {t('intelligence.new')} </button>
          <button
            type="button"
            onClick={signOut}
            title={t('intelligence.signOutOfSupportChat')}
            aria-label={t('intelligence.signOutOfSupportChat')}
            className="rounded-lg border border-gray-200 p-1 text-gray-500 hover:bg-gray-50 dark:border-gray-700 dark:text-gray-300"
          >
            <LogOut size={12} />
          </button>
        </div>
      </div>

      {listOpen && (
        <aside
          aria-label={t('intelligence.yourConversations')}
          className="max-h-36 overflow-y-auto rounded-lg border border-gray-200 bg-gray-50 p-1.5 dark:border-gray-700 dark:bg-gray-900/50"
        >
          {conversations.length === 0 ? (
            <p className="px-2 py-1 text-xs text-gray-500">
              {t('intelligence.noConversationsYet')} </p>
          ) : (
            conversations.map((conversation) => (
              <div
                key={conversation.id}
                className="flex items-center gap-1 rounded px-2 py-1 text-xs text-gray-600 hover:bg-white dark:text-gray-300 dark:hover:bg-gray-800"
              >
                <button
                  type="button"
                  onClick={() => void openConversation(conversation.id)}
                  className="min-w-0 flex-1 truncate text-left"
                >
                  {conversation.title ?? `Conversation ${conversation.id}`}
                </button>
                <button
                  type="button"
                  onClick={() => void removeConversation(conversation.id)}
                  aria-label={`Delete conversation ${conversation.id}`}
                  className="rounded p-0.5 text-gray-500 hover:text-red-600"
                >
                  <Trash2 size={12} />
                </button>
              </div>
            ))
          )}
        </aside>
      )}

      {error && error.includes('expired') && (
        <p
          role="alert"
          className="flex items-center gap-1.5 rounded-lg bg-amber-50 p-2 text-xs text-amber-800 dark:bg-amber-900/20 dark:text-amber-300"
        >
          <AlertTriangle size={13} /> {error}
        </p>
      )}

      <div className="min-h-0 flex-1">
        <ChatThread
          messages={messages}
          loading={loading}
          error={error}
          suggestions={CUSTOMER_SUGGESTIONS}
          showSuggestions
          onSend={(question) => void send(question)}
          onRetry={retry}
          placeholder={t('common.askAboutAProductOr')}
          ariaLabel="Customer assistant"
        />
      </div>
    </div>
  );
}

interface RestrictedRolePanelProps {
  profile: ReturnType<typeof getRoleChatProfile>;
  hasPermission: (permission: string) => boolean;
  onOpenCustomerSupport: () => void;
  onNavigate: () => void;
}

function RestrictedRolePanel({
  profile,
  hasPermission,
  onOpenCustomerSupport,
  onNavigate,
}: RestrictedRolePanelProps) {
  const { t } = useLocale();
  const links = profile.quickLinks.filter(
    (link) =>
      !link.anyOf?.length ||
      link.anyOf.some((permission) => hasPermission(permission)),
  );

  return (
    <div className="flex flex-1 flex-col justify-between gap-4 overflow-y-auto p-1">
      <div className="space-y-3">
        <div className="rounded-xl border border-amber-200 bg-amber-50/70 p-3.5 dark:border-amber-800/60 dark:bg-amber-900/20">
          <div className="flex items-start gap-2.5">
            <Lock
              size={16}
              className="mt-0.5 shrink-0 text-amber-600 dark:text-amber-400"
            />
            <div>
              <p className="text-xs font-semibold text-amber-900 dark:text-amber-200">
                {t('intelligence.staffAiAssistantIsNot')} {profile.badgeLabel}
              </p>
              <p className="mt-1 text-xs text-amber-800/90 dark:text-amber-300/90">
                {t('intelligence.thisRoleDoesNotHold')} <code>{t('intelligence.aiAssistantUse')}</code>{' '}
                {t('intelligence.permissionAskASuperAdmin')} </p>
            </div>
          </div>
        </div>

        {links.length > 0 && (
          <div>
            <p className="mb-2 text-[11px] font-semibold uppercase tracking-wide text-gray-500">
              {t('intelligence.quickShortcutsForYourRole')} </p>
            <div className="grid grid-cols-1 gap-1.5">
              {links.map((link) => (
                <Link
                  key={link.href}
                  href={link.href}
                  onClick={onNavigate}
                  className="flex items-center justify-between rounded-lg border border-gray-200 px-3 py-2 text-xs font-medium text-gray-700 hover:bg-gray-50 dark:border-gray-700 dark:text-gray-200 dark:hover:bg-gray-700/50"
                >
                  <span>{link.label}</span>
                  <ExternalLink size={13} className="text-gray-500" />
                </Link>
              ))}
            </div>
          </div>
        )}
      </div>

      <div className="border-t border-gray-200 pt-3 dark:border-gray-700">
        <button
          type="button"
          onClick={onOpenCustomerSupport}
          className="w-full rounded-lg border border-blue-200 bg-blue-50 px-3 py-2 text-xs font-medium text-blue-700 hover:bg-blue-100 dark:border-blue-800 dark:bg-blue-900/30 dark:text-blue-300 dark:hover:bg-blue-900/50"
        >
          {t('intelligence.openCustomerSupportChat')} </button>
      </div>
    </div>
  );
}
