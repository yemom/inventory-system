'use client';

import dynamic from 'next/dynamic';

const ChatbotWidget = dynamic(() => import('@/components/chat/ChatbotWidget'), {
  loading: () => null,
  ssr: false,
});

export default function LazyChatbot() {
  return <ChatbotWidget />;
}
