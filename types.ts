export type PaymentStatus = 'paid' | 'pending' | 'partial';
export type PaymentMode = 'cash' | 'upi' | 'bank' | 'none';
export type ExpenseCategory = 'safai' | 'light' | 'water' | 'watchman' | 'repair' | 'other';
export type RequestStatus = 'pending' | 'approved' | 'rejected';

export const BOOTSTRAP_ADMIN_EMAIL = 'milan.bhatt@gujaratvidyapith.org';

export const SCHEMA_LIMITS = {
  SOCIETY_NAME_MAX: 80,
  UPI_ID_MAX: 80,
  NOTICE_MAX: 300,
  DISPLAY_NAME_MAX: 80,
  HOUSE_CODE_MAX: 16,
  RESIDENT_NAME_MAX: 80,
  PHONE_MAX: 20,
  NOTE_MAX: 200,
  RECEIPT_NO_MAX: 32,
  REF_NO_MAX: 60,
  EXPENSE_TITLE_MAX: 100,
  AMOUNT_MAX: 100000,
  EXPENSE_AMOUNT_MAX: 500000,
} as const;

export const HOUSE_ID_PATTERN = /^house_(0[1-9]|[12][0-9]|30)$/;
export const MONTH_KEY_PATTERN = /^[0-9]{4}-(0[1-9]|1[0-2])$/;

export interface Society {
  name: string;
  defaultMonthlyAmount: number;
  totalHouses: number;
  upiId: string;
  adminNotice: string;
  updatedBy: string;
  updatedAt?: unknown;
}

export interface UserProfile {
  uid: string;
  displayName: string;
  linkedHouseNumber: number;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface UserPrivateInfo {
  uid: string;
  email: string;
  phone: string;
  updatedAt?: unknown;
}

export interface AdminRole {
  uid: string;
  label: string;
  grantedBy: string;
  grantedAt?: unknown;
}

export interface House {
  houseId: string;
  houseNumber: number;
  houseCode: string;
  residentName: string;
  monthlyAmount: number;
  memberUid: string;
  isActive: boolean;
  updatedAt?: unknown;
}

export interface HouseContact {
  houseId: string;
  phone: string;
  notes: string;
  updatedAt?: unknown;
}

export interface Contribution {
  contributionId: string;
  monthKey: string;
  houseId: string;
  houseNumber: number;
  residentName: string;
  memberUid: string;
  expectedAmount: number;
  paidAmount: number;
  status: PaymentStatus;
  paymentMode: PaymentMode;
  receiptNo: string;
  note: string;
  paidDate: string;
  recordedBy: string;
  updatedAt?: unknown;
}

export interface HouseLedgerSummary {
  houseNumber: number;
  houseCode: string;
  residentName: string;
  status: PaymentStatus;
  expectedAmount: number;
  paidAmount: number;
  paymentMode: PaymentMode;
  paidDate: string;
  receiptNo: string;
}

export interface MonthlyLedger {
  monthKey: string;
  totalExpected: number;
  totalCollected: number;
  paidCount: number;
  pendingCount: number;
  housesStatus: Record<string, HouseLedgerSummary>;
  updatedBy: string;
  updatedAt?: unknown;
}

export interface PaymentRequest {
  requestId: string;
  requesterUid: string;
  requesterName: string;
  houseId: string;
  houseNumber: number;
  monthKey: string;
  amount: number;
  paymentMode: 'upi' | 'cash' | 'bank';
  referenceNo: string;
  note: string;
  status: RequestStatus;
  reviewedBy: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface Expense {
  expenseId: string;
  monthKey: string;
  title: string;
  category: ExpenseCategory;
  amount: number;
  expenseDate: string;
  note: string;
  visibility: 'society';
  createdBy: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export const GUJARATI_MONTHS = [
  'જાન્યુઆરી',
  'ફેબ્રુઆરી',
  'માર્ચ',
  'એપ્રિલ',
  'મે',
  'જૂન',
  'જુલાઈ',
  'ઓગસ્ટ',
  'સપ્ટેમ્બર',
  'ઓક્ટોબર',
  'નવેમ્બર',
  'ડિસેમ્બર',
];

export function formatHouseId(num: number): string {
  const clamped = Math.max(1, Math.min(30, Math.floor(num)));
  return `house_${String(clamped).padStart(2, '0')}`;
}

export function formatHouseCode(num: number): string {
  const clamped = Math.max(1, Math.min(30, Math.floor(num)));
  return `મકાન ${String(clamped).padStart(2, '0')}`;
}

export function getCurrentMonthKey(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  return `${y}-${m}`;
}

export function formatMonthLabel(monthKey: string): string {
  const [yStr, mStr] = monthKey.split('-');
  const mIdx = Number(mStr) - 1;
  const monthName = GUJARATI_MONTHS[mIdx] || mStr;
  return `${monthName} ${yStr}`;
}

export function shiftMonthKey(monthKey: string, delta: number): string {
  const [yStr, mStr] = monthKey.split('-');
  const d = new Date(Number(yStr), Number(mStr) - 1 + delta, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

export function formatINR(amount: number): string {
  return `₹${Number(amount || 0).toLocaleString('en-IN')}`;
}

export function getTodayIsoDate(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function clampStr(val: string, maxLen: number): string {
  return val.trim().slice(0, maxLen);
}

export const PAYMENT_MODE_LABELS: Record<PaymentMode, string> = {
  cash: 'રોકડ',
  upi: 'UPI',
  bank: 'બેંક',
  none: '-',
};

export const STATUS_LABELS: Record<PaymentStatus, string> = {
  paid: 'ભરાયેલ',
  pending: 'બાકી',
  partial: 'અપૂર્ણ',
};

export const EXPENSE_CATEGORY_LABELS: Record<ExpenseCategory, string> = {
  safai: 'સફાઈ',
  light: 'લાઇટ બિલ',
  water: 'પાણી',
  watchman: 'વોચમેન',
  repair: 'રિપેરિંગ',
  other: 'અન્ય',
};

export type ExtraEntryType = 'extra_falo' | 'other_amount';

export interface ExtraContribution {
  entryId: string;
  monthKey: string;
  houseNumber: number;
  contributorName: string;
  entryType: ExtraEntryType;
  title: string;
  amount: number;
  paymentMode: 'cash' | 'upi' | 'bank';
  receiptNo: string;
  entryDate: string;
  note: string;
  visibility: 'society';
  createdBy: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export const EXTRA_ENTRY_TYPE_LABELS: Record<ExtraEntryType, string> = {
  extra_falo: 'વધારાનો ફાળો',
  other_amount: 'બીજી / અન્ય રકમ',
};

export function formatMultiMonthNoteTag(monthCount: number, userNote: string): string {
  const count = Math.max(1, Math.min(12, Math.floor(monthCount || 1)));
  const trimmed = (userNote || '').trim();
  if (count <= 1) return clampStr(trimmed, SCHEMA_LIMITS.NOTE_MAX);
  return clampStr(
    `[${count} મહિના]${trimmed ? ` ${trimmed}` : ''}`,
    SCHEMA_LIMITS.NOTE_MAX
  );
}

export function parseMultiMonthNoteTag(note: string): {
  monthCount: number;
  cleanNote: string;
} {
  const raw = (note || '').trim();
  const match = raw.match(/^\[(\d{1,2})\s*મહિના\]\s*(.*)$/);
  if (!match) {
    return { monthCount: 1, cleanNote: raw };
  }
  const parsed = Math.max(1, Math.min(12, Number(match[1]) || 1));
  return { monthCount: parsed, cleanNote: (match[2] || '').trim() };
}


