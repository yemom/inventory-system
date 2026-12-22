'use client';

import dynamic from 'next/dynamic';
import { useState } from 'react';
import { useAuth } from '@/lib/auth/AuthProvider';
import { resolveChatbotMode } from '@/lib/chatbot/roleConfig';
import { useLocale } from '@/i18n';

const loadChatbotWidget = () => import('@/components/chat/ChatbotWidget');

const ChatbotWidget = dynamic(loadChatbotWidget, {
  loading: () => null,
  ssr: false,
});

/**
 * Renders only a lightweight floating launcher button on initial page load so
 * pages like /login and /sales/pos do not parse or evaluate the full chatbot
 * bundle until the user interacts with it.
 */
export default function LazyChatbot() {
  const [activated, setActivated] = useState(false);
  const { user, hasPermission } = useAuth();
  const { t } = useLocale();

  if (activated) {
    return <ChatbotWidget initialOpen />;
  }

  const activeMode = resolveChatbotMode(user, hasPermission);

  return (
    <button
      type="button"
      onClick={() => setActivated(true)}
      onPointerEnter={() => void loadChatbotWidget()}
      onFocus={() => void loadChatbotWidget()}
      aria-label={t('intelligence.openChatbot')}
      aria-expanded={false}
      title={t('intelligence.openChatbot')}
      data-testid="chatbot-launcher"
      data-chatbot-role={user?.role ?? 'CUSTOMER'}
      data-chatbot-mode={activeMode}
      className="fixed bottom-5 right-5 z-40 flex h-14 w-14 items-center justify-center rounded-full bg-blue-600 text-white shadow-lg ring-4 ring-blue-600/15 transition-all hover:scale-105 hover:bg-blue-700 focus:outline-none focus:ring-blue-500/40"
    >
      <svg
        width="24"
        height="24"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z" />
      </svg>
    </button>
  );
}
