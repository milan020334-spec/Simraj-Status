import React, { useState } from 'react';
import { Building2, Check } from 'lucide-react';
import { initializeSocietyAnd30Houses } from '../services/firestoreService';

interface Props {
  adminUid: string;
  onComplete: () => void;
}

export const BootstrapSocietyCard: React.FC<Props> = ({ adminUid, onComplete }) => {
  const [societyName, setSocietyName] = useState('શાંતિનિકેતન સોસાયટી (૩૦ મકાન)');
  const [defaultAmount, setDefaultAmount] = useState('500');
  const [upiId, setUpiId] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const handleInit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    try {
      await initializeSocietyAnd30Houses(
        adminUid,
        societyName,
        Number(defaultAmount) || 500,
        upiId
      );
      onComplete();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'સેટઅપ કરવામાં ભૂલ આવી.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="max-w-xl mx-auto my-8 bg-white border border-slate-200 rounded-2xl p-6 sm:p-8 space-y-6">
      <div className="flex items-start gap-4">
        <div className="w-12 h-12 rounded-2xl bg-teal-50 text-teal-700 flex items-center justify-center shrink-0">
          <Building2 className="w-6 h-6" />
        </div>
        <div>
          <h2 className="text-xl font-bold text-slate-900">૩૦ મકાનોનો ડેટાબેઝ શરૂ કરો</h2>
          <p className="text-sm text-slate-600 mt-1">
            તમે એડમિન છો. નીચેની વિગતો ભરીને મકાન ૧ થી ૩૦ માટેનું રજિસ્ટર એક જ ક્લિકમાં તૈયાર કરો.
          </p>
        </div>
      </div>

      <form onSubmit={handleInit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-slate-800 mb-1.5">સોસાયટીનું નામ</label>
          <input
            type="text"
            required
            maxLength={80}
            value={societyName}
            onChange={(e) => setSocietyName(e.target.value)}
            className="w-full min-h-[44px] px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-700"
            placeholder="દા.ત. ગોકુલધામ સોસાયટી"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-slate-800 mb-1.5">
              માસિક ફાળો (₹ પ્રતિ મકાન)
            </label>
            <input
              type="number"
              required
              min={0}
              max={100000}
              value={defaultAmount}
              onChange={(e) => setDefaultAmount(e.target.value)}
              className="w-full min-h-[44px] px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm font-mono tabular-nums text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-700"
            />
            <div className="flex flex-wrap gap-1.5 mt-2">
              {['500', '1000', '1500', '2000'].map((amt) => (
                <button
                  key={amt}
                  type="button"
                  onClick={() => setDefaultAmount(amt)}
                  className={`px-2.5 py-1 rounded-lg text-xs font-mono border cursor-pointer ${
                    defaultAmount === amt
                      ? 'bg-teal-700 text-white border-teal-700'
                      : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
                  }`}
                >
                  ₹{amt}
                </button>
              ))}
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-800 mb-1.5">
              UPI ID (વૈકલ્પિક)
            </label>
            <input
              type="text"
              maxLength={80}
              value={upiId}
              onChange={(e) => setUpiId(e.target.value)}
              className="w-full min-h-[44px] px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-700"
              placeholder="society@okaxis"
            />
          </div>
        </div>

        {error && (
          <p className="text-xs text-red-700 bg-red-50 border border-red-200 rounded-xl p-3">{error}</p>
        )}

        <button
          type="submit"
          disabled={submitting}
          className="w-full min-h-[48px] px-5 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white text-sm font-semibold flex items-center justify-center gap-2 transition-colors cursor-pointer"
        >
          <Check className="w-4 h-4" />
          <span>{submitting ? 'ડેટાબેઝ બની રહ્યો છે...' : '૩૦ મકાનનો ડેટાબેઝ બનાવો'}</span>
        </button>
      </form>
    </div>
  );
};
