// src/app/layout.tsx
import './globals.css';
import { ReactNode } from 'react';
import QueryProvider from '@/providers/QueryProvider';
import { ThemeProvider } from '@/providers/ThemeProvider';
import { ToastProvider } from '@/components/ui/ToastProvider';
import { AuthProvider } from '@/lib/auth/AuthProvider';
import ChatbotWidget from '@/components/chat/ChatbotWidget';
import { LocaleProvider } from '@/i18n';

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" dir="ltr" className="font-sans">
      <body className="bg-background text-foreground min-h-screen">
        <LocaleProvider>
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
        </LocaleProvider>
      </body>
    </html>
  );
}
