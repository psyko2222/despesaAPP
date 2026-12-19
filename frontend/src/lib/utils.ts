import { type ClassValue, clsx } from "clsx"
import { twMerge } from "tailwind-merge"

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

// Money formatting (Portuguese)
export function formatMoney(cents: number): string {
  const euros = cents / 100;
  return new Intl.NumberFormat('pt-PT', {
    style: 'currency',
    currency: 'EUR'
  }).format(euros);
}

// Date formatting (Portuguese)
export function formatDate(date: string | Date): string {
  const dateObj = typeof date === 'string' ? new Date(date) : date;
  return new Intl.DateTimeFormat('pt-PT', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric'
  }).format(dateObj);
}

// Financial period helpers (same logic as Android app)
export function financialPeriod(startMonth: string): { start: Date; end: Date } {
  const [year, month] = startMonth.split('-').map(Number);
  const startDate = new Date(year, month - 1, 21);
  const endDate = new Date(year, month, 20); // Next month, day 20
  return { start: startDate, end: endDate };
}

export function currentFinancialPeriodMonth(date: Date = new Date()): string {
  if (date.getDate() >= 21) {
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;
  } else {
    const prevMonth = new Date(date.getFullYear(), date.getMonth() - 1, 1);
    return `${prevMonth.getFullYear()}-${String(prevMonth.getMonth() + 1).padStart(2, '0')}`;
  }
}

export function adjustedDebitDate(month: string, originalDay: number): string {
  const [year, monthNum] = month.split('-').map(Number);
  const lastDay = new Date(year, monthNum, 0).getDate();
  let day = Math.min(originalDay, lastDay);
  let date = new Date(year, monthNum - 1, day);
  
  // Skip weekends (Saturday = 6, Sunday = 0)
  while (date.getDay() === 0 || date.getDay() === 6) {
    date.setDate(date.getDate() + 1);
  }
  
  return date.toISOString().split('T')[0];
}

export function normalizedRecurrenceMonths(months: number): number {
  return Math.max(1, Math.min(60, months));
}

export function recurrenceLabel(months: number): string {
  const normalized = normalizedRecurrenceMonths(months);
  switch (normalized) {
    case 1: return 'Mensal';
    case 2: return 'Bimestral';
    case 3: return 'Trimestral';
    case 6: return 'Semestral';
    case 12: return 'Anual';
    case 24: return 'Bi-anual';
    case 36: return 'Tri-anual';
    default: return `A cada ${normalized} meses`;
  }
}

// Convert cents to input string
export function centsToInput(cents: number): string {
  return (cents / 100).toFixed(2);
}

// Parse input string to cents
export function parseCents(value: string): number | null {
  const cleaned = value.trim()
    .replace('€', '')
    .replace(/\s/g, '')
    .replace(',', '.');
  const parsed = parseFloat(cleaned);
  return isNaN(parsed) ? null : Math.round(parsed * 100);
}

// Trend comparison
export function compareValues(current: number, reference: number | null, tolerance: number): any {
  if (reference === null || reference === 0) {
    return { percent: 0, direction: 'UNKNOWN' };
  }
  
  const percent = ((current - reference) / reference) * 100;
  let direction: 'DOWN' | 'STABLE' | 'UP' = 'STABLE';
  
  if (percent < -tolerance) {
    direction = 'DOWN';
  } else if (percent > tolerance) {
    direction = 'UP';
  }
  
  return { percent, direction };
}

// Month navigation
export function getNextMonth(month: string): string {
  const [year, monthNum] = month.split('-').map(Number);
  const date = new Date(year, monthNum - 1, 1);
  date.setMonth(date.getMonth() + 1);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;
}

export function getPreviousMonth(month: string, offset: number = 1): string {
  const [year, monthNum] = month.split('-').map(Number);
  const date = new Date(year, monthNum - 1, 1);
  date.setMonth(date.getMonth() - offset);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;
}

// Get month name in Portuguese
export function getMonthName(month: string): string {
  const [year, monthNum] = month.split('-').map(Number);
  const date = new Date(year, monthNum - 1, 1);
  return new Intl.DateTimeFormat('pt-PT', { month: 'long', year: 'numeric' }).format(date);
}

// Get financial period display with explicit dates
export function getFinancialPeriodDisplay(month: string): string {
  const [year, monthNum] = month.split('-').map(Number);
  
  // Calculate start date (21 of the month)
  const startDate = new Date(year, monthNum - 1, 21);
  const startDay = startDate.getDate();
  const startMonthName = new Intl.DateTimeFormat('pt-PT', { month: 'short' }).format(startDate);
  
  // Calculate end date (20 of NEXT month)
  const endDate = new Date(year, monthNum, 20); // monthNum = next month
  const endDay = endDate.getDate();
  const endMonthName = new Intl.DateTimeFormat('pt-PT', { month: 'short' }).format(endDate);
  
  // Use the end month name for the period name (the month we're looking at)
  const monthName = new Intl.DateTimeFormat('pt-PT', { month: 'long' }).format(endDate);
  
  return `${monthName.charAt(0).toUpperCase() + monthName.slice(1)} ${year} (${startDay} ${startMonthName} - ${endDay} ${endMonthName})`;
}

// Calculate deadline dates for payment
export function getPaymentDeadlines(month: string): { day1: Date; day20: Date } {
  const [year, monthNum] = month.split('-').map(Number);
  
  // Day 1 of NEXT month (the month after the period starts)
  const day1 = new Date(year, monthNum, 1); // monthNum = next month
  
  // Day 20 of NEXT month (following the financial cycle)
  const day20 = new Date(year, monthNum, 20); // monthNum = next month
  
  return { day1, day20 };
}

// Format amount with "sem valor" for variable expenses
export function formatAmount(amountCents: number, fixedAmount: number): string {
  if (amountCents === 0 && fixedAmount === 0) {
    return 'Sem valor';
  }
  return formatMoney(amountCents);
}

// Detects if running inside the native Capacitor Android APK / WebView
export function isNativeAndroidApp(): boolean {
  if (typeof window === 'undefined') return false;
  const win = window as any;
  const isCapacitorAndroid = Boolean(
    (win.Capacitor?.isNativePlatform?.() && win.Capacitor?.getPlatform?.() === 'android') ||
    win.Capacitor?.getPlatform?.() === 'android'
  );
  const isAndroidWebView = /; wv\)/i.test(window.navigator.userAgent || '');
  return isCapacitorAndroid || isAndroidWebView;
}

// Detects if running as an installed PWA or native Capacitor app (APK)
export function isStandaloneApp(): boolean {
  if (typeof window === 'undefined') return false;
  const win = window as any;
  const nav = window.navigator as any;
  const isCapacitorNative = Boolean(
    win.Capacitor?.isNativePlatform?.() ||
    win.Capacitor?.getPlatform?.() === 'ios' ||
    isNativeAndroidApp()
  );
  const isDisplayStandalone = window.matchMedia('(display-mode: standalone)').matches;
  const isIosStandalone = nav.standalone === true;

  return isCapacitorNative || isDisplayStandalone || isIosStandalone;
}

// Optional bridge helpers for native Android widgets (no-op on web browsers)
export function syncAndroidWidgetToken(token: string | null): void {
  if (typeof window === 'undefined') return;
  try {
    const bridge = (window as any).AndroidWidget;
    if (!bridge) return;
    if (token) {
      bridge.setToken?.(token);
    } else {
      bridge.clearToken?.();
    }
  } catch {
    // Ignore bridge errors silently
  }
}

export function refreshAndroidWidgets(): void {
  if (typeof window === 'undefined') return;
  try {
    (window as any).AndroidWidget?.refreshWidgets?.();
  } catch {
    // Ignore bridge errors silently
  }
}
