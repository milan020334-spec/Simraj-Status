import React, { useEffect, useState } from 'react';
import { CheckCircle2, Download, ExternalLink, Image as ImageIcon, MessageCircle, Printer, X } from 'lucide-react';
import { formatINR, formatMonthLabel, PAYMENT_MODE_LABELS, PaymentMode } from '../types';
import { buildWhatsAppUrl } from '../utils/whatsapp';

export interface ReceiptData {
  societyName: string;
  houseNumber: number;
  houseCode: string;
  residentName: string;
  monthKey: string;
  paidAmount: number;
  paymentMode: PaymentMode;
  paidDate: string;
  receiptNo: string;
  note?: string;
  phone?: string;
  subtitle?: string;
}

interface Props {
  receipt: ReceiptData | null;
  onClose: () => void;
}

interface GeneratedReceiptPng {
  blob: Blob;
  file: File;
  dataUrl: string;
  fileName: string;
}

function loadBrandLogo(): Promise<HTMLImageElement | null> {
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    const timer = window.setTimeout(() => resolve(null), 500);
    img.onload = () => {
      window.clearTimeout(timer);
      resolve(img);
    };
    img.onerror = () => {
      window.clearTimeout(timer);
      resolve(null);
    };
    img.src = '/assets/aistudio/image_23af1a46.png';
  });
}

function wrapTextLines(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number,
  maxLines = 3
): string[] {
  const words = (text || '-').split(/\s+/).filter(Boolean);
  if (words.length === 0) return ['-'];

  const lines: string[] = [];
  let current = '';

  for (const word of words) {
    const candidate = current ? `${current} ${word}` : word;
    if (ctx.measureText(candidate).width <= maxWidth) {
      current = candidate;
    } else {
      if (current) {
        lines.push(current);
        if (lines.length >= maxLines) break;
        current = word;
      } else {
        lines.push(word);
        if (lines.length >= maxLines) break;
        current = '';
      }
    }
  }

  if (current && lines.length < maxLines) {
    lines.push(current);
  }

  if (lines.length === maxLines && words.join(' ').length > lines.join(' ').length) {
    const lastIdx = lines.length - 1;
    lines[lastIdx] = `${lines[lastIdx].slice(0, Math.max(1, lines[lastIdx].length - 1))}…`;
  }

  return lines;
}

async function generateReceiptPngAsset(receipt: ReceiptData): Promise<GeneratedReceiptPng | null> {
  const scale = 2;
  const width = 800;

  // Prepare rows first so canvas height adapts cleanly
  const rows: [string, string][] = [
    ['મકાન / સ્ત્રોત', receipt.houseCode],
    ['નામ / રહેવાસી', receipt.residentName],
    ['માસ / વર્ષ', formatMonthLabel(receipt.monthKey)],
    ['ભર્યાની તારીખ', receipt.paidDate || '-'],
    ['ચુકવણીનું માધ્યમ', PAYMENT_MODE_LABELS[receipt.paymentMode] || '-'],
  ];
  if (receipt.subtitle) {
    rows.unshift(['વિગત / પ્રકાર', receipt.subtitle]);
  }
  if (receipt.note) {
    rows.push(['નોંધ', receipt.note]);
  }

  // Offscreen measurement context
  const measureCanvas = document.createElement('canvas');
  const mCtx = measureCanvas.getContext('2d');
  if (!mCtx) return null;
  mCtx.font = 'bold 19px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';

  const wrappedRows = rows.map(([label, value]) => ({
    label,
    lines: wrapTextLines(mCtx, value, 410, 3),
  }));

  const rowsHeight = wrappedRows.reduce((acc, r) => acc + Math.max(48, 24 + r.lines.length * 26), 0);
  const headerHeight = 136;
  const totalBoxTop = headerHeight + 34 + rowsHeight + 16;
  const height = Math.max(660, totalBoxTop + 136);

  const canvas = document.createElement('canvas');
  canvas.width = width * scale;
  canvas.height = height * scale;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  ctx.scale(scale, scale);

  // Background
  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, width, height);

  // Subtle outer border
  ctx.strokeStyle = '#E2E8F0';
  ctx.lineWidth = 2;
  ctx.strokeRect(1, 1, width - 2, height - 2);

  // Header band
  ctx.fillStyle = '#0F766E';
  ctx.fillRect(0, 0, width, headerHeight);

  // Optional society brand logo badge on top-right
  const logoImg = await loadBrandLogo();
  if (logoImg) {
    const badgeW = 112;
    const badgeH = 54;
    const badgeX = width - 48 - badgeW;
    const badgeY = 38;
    ctx.save();
    ctx.beginPath();
    ctx.roundRect(badgeX, badgeY, badgeW, badgeH, 10);
    ctx.clip();
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(badgeX, badgeY, badgeW, badgeH);
    ctx.drawImage(logoImg, badgeX, badgeY, badgeW, badgeH);
    ctx.restore();
  }

  ctx.fillStyle = '#CCFBF1';
  ctx.font = '600 18px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';
  ctx.fillText(
    receipt.subtitle ? `મંજૂર રસીદ · ${receipt.subtitle}` : 'મંજૂર રસીદ · ફાળો જમા',
    48,
    46
  );

  ctx.fillStyle = '#FFFFFF';
  ctx.font = 'bold 28px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';
  ctx.fillText(receipt.societyName, 48, 86);

  ctx.fillStyle = '#E2E8F0';
  ctx.font = '500 16px "JetBrains Mono", monospace';
  ctx.fillText(`રસીદ નં: ${receipt.receiptNo || '-'}`, 48, 116);

  // Detail rows
  let y = headerHeight + 48;
  for (const row of wrappedRows) {
    ctx.fillStyle = '#64748B';
    ctx.font = '500 19px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';
    ctx.fillText(row.label, 48, y);

    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 19px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';
    ctx.textAlign = 'right';
    row.lines.forEach((line, idx) => {
      ctx.fillText(line, width - 48, y + idx * 25);
    });
    ctx.textAlign = 'left';

    const rowHeight = Math.max(48, 24 + row.lines.length * 26);
    const dividerY = y + rowHeight - 28;
    ctx.strokeStyle = '#E2E8F0';
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(48, dividerY);
    ctx.lineTo(width - 48, dividerY);
    ctx.stroke();

    y += rowHeight;
  }

  // Total box
  const boxY = Math.max(y + 8, totalBoxTop);
  ctx.fillStyle = '#F0FDFA';
  ctx.beginPath();
  ctx.roundRect(48, boxY, width - 96, 86, 14);
  ctx.fill();
  ctx.strokeStyle = '#99F6E4';
  ctx.lineWidth = 1.5;
  ctx.stroke();

  ctx.fillStyle = '#0F766E';
  ctx.font = '600 20px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';
  ctx.fillText('જમા થયેલ કુલ રકમ', 72, boxY + 50);

  ctx.fillStyle = '#0F766E';
  ctx.font = 'bold 34px "JetBrains Mono", monospace';
  ctx.textAlign = 'right';
  ctx.fillText(formatINR(receipt.paidAmount), width - 72, boxY + 54);
  ctx.textAlign = 'left';

  // Footer note
  ctx.fillStyle = '#94A3B8';
  ctx.font = '500 13px "Noto Sans Gujarati", "Plus Jakarta Sans", sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText(`${receipt.societyName} · સત્તાવાર ડિજિટલ રસીદ`, width / 2, height - 20);
  ctx.textAlign = 'left';

  const fileName = `Receipt_${receipt.monthKey}_${receipt.houseNumber > 0 ? `M${receipt.houseNumber}` : 'Extra'}.png`;
  const dataUrl = canvas.toDataURL('image/png');
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'));
  if (!blob) return null;

  const file = new File([blob], fileName, { type: 'image/png' });
  return { blob, file, dataUrl, fileName };
}

export const ReceiptModal: React.FC<Props> = ({ receipt, onClose }) => {
  const [sharingPhoto, setSharingPhoto] = useState(false);
  const [downloadingPng, setDownloadingPng] = useState(false);
  const [shareFeedback, setShareFeedback] = useState<{
    type: 'shared' | 'fallback' | 'error';
    message: string;
  } | null>(null);

  useEffect(() => {
    setShareFeedback(null);
    setSharingPhoto(false);
    setDownloadingPng(false);
  }, [receipt]);

  if (!receipt) return null;

  // Opens WhatsApp chat without any prefilled text so only the receipt image is sent
  const waChatOnlyUrl = buildWhatsAppUrl(receipt.phone || '');

  const triggerPngDownload = (dataUrl: string, fileName: string) => {
    const link = document.createElement('a');
    link.download = fileName;
    link.href = dataUrl;
    link.click();
  };

  const handleDownloadPng = async () => {
    setDownloadingPng(true);
    try {
      const asset = await generateReceiptPngAsset(receipt);
      if (asset) {
        triggerPngDownload(asset.dataUrl, asset.fileName);
      }
    } finally {
      setDownloadingPng(false);
    }
  };

  const handleWhatsAppPhotoSend = async () => {
    setSharingPhoto(true);
    setShareFeedback(null);
    try {
      const asset = await generateReceiptPngAsset(receipt);
      if (!asset) {
        setShareFeedback({
          type: 'error',
          message: 'રસીદનો ફોટો બનાવવામાં મુશ્કેલી આવી. ફરી પ્રયાસ કરો.',
        });
        return;
      }

      // 1. Primary path: Native Web Share API with ONLY the receipt PNG file (zero text)
      const canShareFiles =
        typeof navigator !== 'undefined' &&
        typeof navigator.share === 'function' &&
        typeof navigator.canShare === 'function' &&
        navigator.canShare({ files: [asset.file] });

      if (canShareFiles) {
        try {
          await navigator.share({
            files: [asset.file],
          });
          setShareFeedback({
            type: 'shared',
            message: 'રસીદનો ફોટો WhatsApp માં શેર કરવા માટે મોકલાયો.',
          });
          return;
        } catch (err) {
          // User cancelled native share sheet — do nothing
          if (err instanceof Error && err.name === 'AbortError') {
            return;
          }
          // Fall through to desktop/iframe fallback below
        }
      }

      // 2. Fallback (Desktop / Restricted iframe): Copy image to clipboard + download PNG,
      //    and let the user open WhatsApp chat (with zero text) to paste/attach only the image.
      let copiedImage = false;
      try {
        if (
          typeof navigator !== 'undefined' &&
          navigator.clipboard &&
          typeof navigator.clipboard.write === 'function' &&
          typeof ClipboardItem !== 'undefined'
        ) {
          await navigator.clipboard.write([
            new ClipboardItem({ 'image/png': asset.blob }),
          ]);
          copiedImage = true;
        }
      } catch {
        copiedImage = false;
      }

      triggerPngDownload(asset.dataUrl, asset.fileName);

      setShareFeedback({
        type: 'fallback',
        message: copiedImage
          ? 'રસીદનો ફોટો કોપી અને ડાઉનલોડ થઈ ગયો છે. નીચેથી WhatsApp ચેટ ખોલીને સીધો ફોટો Paste (Ctrl+V) અથવા ગેલેરીમાંથી મોકલો.'
          : 'રસીદનો ફોટો ડાઉનલોડ થઈ ગયો છે. નીચેથી WhatsApp ચેટ ખોલીને માત્ર આ રસીદનો ફોટો Attach કરીને મોકલો.',
      });
    } finally {
      setSharingPhoto(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/50 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="bg-white border border-slate-200 rounded-3xl max-w-md w-full max-h-[92vh] overflow-y-auto shadow-xl">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100 no-print sticky top-0 bg-white z-10">
          <h3 className="text-base font-bold text-slate-900">ફાળાની ડિજિટલ રસીદ</h3>
          <button
            type="button"
            onClick={onClose}
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:text-slate-900 hover:bg-slate-100 transition-colors cursor-pointer"
            aria-label="બંધ કરો"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="p-6 space-y-5">
          <div className="text-center border-b border-dashed border-slate-200 pb-4">
            <p className="text-xs font-medium text-teal-700">
              {receipt.subtitle ? `મંજૂર રસીદ · ${receipt.subtitle}` : 'મંજૂર રસીદ · ફાળો જમા'}
            </p>
            <h4 className="text-lg font-bold text-slate-900 mt-1">{receipt.societyName}</h4>
            <p className="text-xs font-mono text-slate-500 mt-1">
              રસીદ નં: {receipt.receiptNo || '-'}
            </p>
          </div>

          <div className="space-y-3 text-sm">
            {receipt.subtitle && (
              <div className="flex items-center justify-between py-1 border-b border-slate-100">
                <span className="text-slate-500">વિગત / પ્રકાર</span>
                <span className="font-semibold text-teal-800">{receipt.subtitle}</span>
              </div>
            )}
            <div className="flex items-center justify-between py-1 border-b border-slate-100">
              <span className="text-slate-500">મકાન / સ્ત્રોત</span>
              <span className="font-semibold text-slate-900">{receipt.houseCode}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-100">
              <span className="text-slate-500">નામ / રહેવાસી</span>
              <span className="font-semibold text-slate-900">{receipt.residentName}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-100">
              <span className="text-slate-500">માસ / વર્ષ</span>
              <span className="font-semibold text-slate-900">{formatMonthLabel(receipt.monthKey)}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-100">
              <span className="text-slate-500">ભર્યાની તારીખ</span>
              <span className="font-mono tabular-nums text-slate-900">{receipt.paidDate || '-'}</span>
            </div>
            <div className="flex items-center justify-between py-1 border-b border-slate-100">
              <span className="text-slate-500">ચુકવણીનું માધ્યમ</span>
              <span className="font-medium text-slate-900">
                {PAYMENT_MODE_LABELS[receipt.paymentMode] || '-'}
              </span>
            </div>
            {receipt.note && (
              <div className="flex items-start justify-between gap-4 py-1 border-b border-slate-100">
                <span className="text-slate-500 shrink-0">નોંધ</span>
                <span className="text-right text-slate-700 text-xs">{receipt.note}</span>
              </div>
            )}
          </div>

          <div className="bg-slate-50 border border-slate-200 rounded-2xl p-4 flex items-center justify-between">
            <span className="text-sm font-medium text-slate-600">જમા થયેલ રકમ</span>
            <span className="text-2xl font-bold font-mono tabular-nums text-teal-700">
              {formatINR(receipt.paidAmount)}
            </span>
          </div>

          {shareFeedback && (
            <div
              className={`rounded-2xl p-3.5 text-xs space-y-2.5 border no-print ${
                shareFeedback.type === 'error'
                  ? 'bg-rose-50 border-rose-200 text-rose-800'
                  : 'bg-emerald-50 border-emerald-200 text-emerald-900'
              }`}
            >
              <div className="flex items-start gap-2">
                {shareFeedback.type === 'fallback' ? (
                  <ImageIcon className="w-4 h-4 text-emerald-700 shrink-0 mt-0.5" />
                ) : (
                  <CheckCircle2 className="w-4 h-4 text-emerald-700 shrink-0 mt-0.5" />
                )}
                <p className="leading-relaxed">{shareFeedback.message}</p>
              </div>
              {shareFeedback.type === 'fallback' && (
                <a
                  href={waChatOnlyUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="min-h-[40px] w-full px-3.5 py-2 rounded-xl bg-emerald-700 hover:bg-emerald-800 text-white text-xs font-semibold inline-flex items-center justify-center gap-1.5 transition-colors"
                >
                  <MessageCircle className="w-4 h-4" />
                  <span>WhatsApp ચેટ ખોલો (માત્ર ફોટો મોકલો)</span>
                  <ExternalLink className="w-3.5 h-3.5" />
                </a>
              )}
            </div>
          )}

          <div className="grid grid-cols-2 gap-2.5 pt-1 no-print">
            <button
              type="button"
              onClick={handleDownloadPng}
              disabled={downloadingPng}
              className="min-h-[44px] px-3.5 py-2.5 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-xs sm:text-sm font-semibold inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
            >
              <Download className="w-4 h-4" />
              <span>{downloadingPng ? 'બને છે...' : 'રસીદ ફોટો (PNG)'}</span>
            </button>
            <button
              type="button"
              onClick={handleWhatsAppPhotoSend}
              disabled={sharingPhoto}
              className="min-h-[44px] px-3.5 py-2.5 rounded-xl bg-emerald-700 hover:bg-emerald-800 disabled:opacity-60 text-white text-xs sm:text-sm font-semibold inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
            >
              <MessageCircle className="w-4 h-4" />
              <span>{sharingPhoto ? 'તૈયાર થાય છે...' : 'WhatsApp ફોટો મોકલો'}</span>
            </button>
            <button
              type="button"
              onClick={() => window.print()}
              className="min-h-[44px] px-3.5 py-2.5 rounded-xl border border-slate-200 text-slate-700 hover:bg-slate-50 text-xs sm:text-sm font-medium inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer"
            >
              <Printer className="w-4 h-4" />
              <span>પ્રિન્ટ / PDF</span>
            </button>
            <button
              type="button"
              onClick={onClose}
              className="min-h-[44px] px-3.5 py-2.5 rounded-xl border border-slate-200 text-slate-700 hover:bg-slate-50 text-xs sm:text-sm font-medium transition-colors cursor-pointer"
            >
              બંધ કરો
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
