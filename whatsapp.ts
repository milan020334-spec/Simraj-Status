import { formatHouseCode, formatINR, formatMonthLabel, PAYMENT_MODE_LABELS, PaymentMode } from '../types';

export function formatWhatsAppPhone(rawPhone: string): string {
  const digits = (rawPhone || '').replace(/\D/g, '');
  if (!digits) return '';
  if (digits.length === 10) return `91${digits}`;
  if (digits.length === 11 && digits.startsWith('0')) return `91${digits.slice(1)}`;
  return digits;
}

export function buildPendingReminderMessage(params: {
  societyName: string;
  houseNumber: number;
  residentName: string;
  monthKey: string;
  pendingAmount: number;
  upiId?: string;
  priorDues?: { monthKey: string; pendingAmount: number }[];
}): string {
  const houseCode = formatHouseCode(params.houseNumber);
  const upiLine = params.upiId ? `\nUPI ID: ${params.upiId}` : '';
  const priorList = params.priorDues || [];
  const priorTotal = priorList.reduce((sum, item) => sum + item.pendingAmount, 0);
  const priorSummary = priorList
    .map((item) => `${formatMonthLabel(item.monthKey)} (${formatINR(item.pendingAmount)})`)
    .join(', ');

  if (params.pendingAmount <= 0 && priorTotal > 0) {
    return (
      `નમસ્તે ${params.residentName} (${houseCode}),\n` +
      `*${params.societyName}* નો આગળના બાકી મહિના (${priorSummary}) નો કુલ માસિક ફાળો *${formatINR(priorTotal)}* જમા કરાવવાનો બાકી છે.\n` +
      `કૃપા કરીને વહેલી તકે ફાળો જમા કરાવવા વિનંતી.${upiLine}\n` +
      `આભાર.`
    );
  }

  const priorLine =
    priorTotal > 0
      ? `\nસાથે આગળના બાકી મહિના: ${priorSummary}.\nકુલ બાકી રકમ: *${formatINR(params.pendingAmount + priorTotal)}*.`
      : '';

  return (
    `નમસ્તે ${params.residentName} (${houseCode}),\n` +
    `*${params.societyName}* નો *${formatMonthLabel(params.monthKey)}* મહિનાનો માસિક ફાળો *${formatINR(params.pendingAmount)}* જમા કરાવવાનો બાકી છે.${priorLine}\n` +
    `કૃપા કરીને વહેલી તકે ફાળો જમા કરાવવા વિનંતી.${upiLine}\n` +
    `આભાર.`
  );
}

export function buildReceiptWhatsAppMessage(params: {
  societyName: string;
  houseNumber: number;
  houseCode?: string;
  residentName: string;
  monthKey: string;
  paidAmount: number;
  paymentMode: PaymentMode;
  paidDate: string;
  receiptNo: string;
  subtitle?: string;
}): string {
  const houseLabel =
    params.houseNumber > 0 ? formatHouseCode(params.houseNumber) : params.houseCode || 'અન્ય / ખાસ ફાળો';
  const titleLine = params.subtitle ? `વિગત: ${params.subtitle}\n` : '';
  return (
    `*${params.societyName} — ફાળાની રસીદ*\n` +
    `રસીદ નં: ${params.receiptNo || '-'}\n` +
    `${titleLine}` +
    `મકાન / સ્ત્રોત: ${houseLabel} (${params.residentName})\n` +
    `માસ: ${formatMonthLabel(params.monthKey)}\n` +
    `જમા રકમ: *${formatINR(params.paidAmount)}* (${PAYMENT_MODE_LABELS[params.paymentMode]})\n` +
    `તારીખ: ${params.paidDate || '-'}\n` +
    `આભાર!`
  );
}

export const DEFAULT_MONTH_END_NOTICE =
  'દરેક સભ્યને વિનંતી છે કે દર મહિનાની 10 તારીખ સુધીમાં માસિક ફાળો જમા કરાવવો.';

export function isMonthEndPeriod(date: Date = new Date()): boolean {
  const year = date.getFullYear();
  const month = date.getMonth();
  const lastDay = new Date(year, month + 1, 0).getDate();
  return date.getDate() >= lastDay - 4;
}

export function buildMonthEndAnnouncementMessage(params: {
  societyName: string;
  upcomingMonthKey: string;
  messageText: string;
  upiId?: string;
  includeHeaderAndUpi?: boolean;
}): string {
  const coreText = (params.messageText || DEFAULT_MONTH_END_NOTICE).trim();
  if (!params.includeHeaderAndUpi) {
    return coreText;
  }
  const upiLine = params.upiId ? `\nUPI ID: ${params.upiId}` : '';
  return (
    `*${params.societyName}*\n` +
    `*${formatMonthLabel(params.upcomingMonthKey)} — માસિક ફાળાની સૂચના*\n\n` +
    `${coreText}${upiLine}\n` +
    `આભાર.`
  );
}

export function buildWhatsAppUrl(phone: string, message?: string): string {
  const cleanPhone = formatWhatsAppPhone(phone);
  if (!message) {
    return cleanPhone ? `https://wa.me/${cleanPhone}` : 'https://wa.me/';
  }
  const encoded = encodeURIComponent(message);
  return cleanPhone ? `https://wa.me/${cleanPhone}?text=${encoded}` : `https://wa.me/?text=${encoded}`;
}
