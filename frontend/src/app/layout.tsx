// src/app/layout.tsx
import './globals.css';
import { ReactNode } from 'react';
import QueryProvider from '@/providers/QueryProvider';
import { ThemeProvider } from '@/providers/ThemeProvider';
import { ToastProvider } from '@/components/ui/ToastProvider';
import { AuthProvider } from '@/lib/auth/AuthProvider';
import ChatbotWidget from '@/components/chat/ChatbotWidget';

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" className="font-sans">
      <body className="bg-background text-foreground min-h-screen">
        <QueryProvider>
          <AuthProvider>
            <ThemeProvider>
              <ToastProvider>
                {children}
                <ChatbotWidget />
              </ToastProvider>
            </ThemeProvider>
          </AuthProvider>
        </QueryProvider>
      </body>
    </html>
  );
}
