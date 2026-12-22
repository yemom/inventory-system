// src/app/layout.tsx
import './globals.css';
import { ReactNode } from 'react';
import type { Metadata } from 'next';
import QueryProvider from '@/providers/QueryProvider';
import { ThemeProvider } from '@/providers/ThemeProvider';
import { ToastProvider } from '@/components/ui/ToastProvider';
import { AuthProvider } from '@/lib/auth/AuthProvider';
import { LocaleProvider } from '@/i18n';
import LazyChatbot from '@/components/layout/LazyChatbot';

export const metadata: Metadata = {
  title: {
    template: '%s | StockFlow',
    default: 'StockFlow — Inventory & Business Management',
  },
  description:
    'StockFlow is a multi-tenant inventory and business management system with warehouse-based inventory, sales, payments, accounting, and point-of-sale workflows.',
  metadataBase: new URL('http://localhost:3005'),
  openGraph: {
    title: {
      template: '%s | StockFlow',
      default: 'StockFlow — Inventory & Business Management',
    },
    description:
      'StockFlow is a multi-tenant inventory and business management system with warehouse-based inventory, sales, payments, accounting, and point-of-sale workflows.',
    type: 'website',
  },
  twitter: {
    card: 'summary',
    title: {
      template: '%s | StockFlow',
      default: 'StockFlow — Inventory & Business Management',
    },
    description:
      'StockFlow is a multi-tenant inventory and business management system with warehouse-based inventory, sales, payments, accounting, and point-of-sale workflows.',
  },
  robots: {
    index: true,
    follow: true,
  },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  const apiBase = process.env.NEXT_PUBLIC_API_BASE_URL;
  let apiOrigin: string | null = null;
  if (apiBase) {
    try {
      apiOrigin = new URL(apiBase).origin;
    } catch {
      apiOrigin = null;
    }
  }
  return (
    <html lang="en" dir="ltr" className="font-sans">
      <head>
        {apiOrigin && <link rel="preconnect" href={apiOrigin} crossOrigin="" />}
      </head>
      <body className="bg-background text-foreground min-h-screen">
        <LocaleProvider>
          <QueryProvider>
            <AuthProvider>
              <ThemeProvider>
                <ToastProvider>
                  {children}
                  <LazyChatbot />
                </ToastProvider>
              </ThemeProvider>
            </AuthProvider>
          </QueryProvider>
        </LocaleProvider>
      </body>
    </html>
  );
}
