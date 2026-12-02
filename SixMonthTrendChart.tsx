import React, { useEffect, useMemo, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { TrendingUp } from 'lucide-react';
import {
  ExtraContribution,
  formatINR,
  formatMonthLabel,
  GUJARATI_MONTHS,
  MonthlyLedger,
  shiftMonthKey,
} from '../types';
import { fetchLedgersForMonths } from '../services/firestoreService';

interface Props {
  monthKey: string;
  currentMonthRegularCollected: number;
  currentMonthPaidCount: number;
  extraContributions: ExtraContribution[];
}

interface ChartPoint {
  monthKey: string;
  shortLabel: string;
  fullLabel: string;
  regular: number;
  extra: number;
  total: number;
  paidCount: number;
}

function formatShortMonth(mk: string): string {
  const [yStr, mStr] = mk.split('-');
  const mIdx = Math.max(0, Math.min(11, Number(mStr) - 1));
  const fullName = GUJARATI_MONTHS[mIdx] || mStr;
  const shortYear = yStr.slice(-2);
  return `${fullName} '${shortYear}`;
}

function formatYAxisCompact(val: number): string {
  if (val >= 100000) return `₹${(val / 100000).toFixed(1)}L`;
  if (val >= 1000) return `₹${Math.round(val / 1000)}k`;
  return `₹${val}`;
}

export const SixMonthTrendChart: React.FC<Props> = ({
  monthKey,
  currentMonthRegularCollected,
  currentMonthPaidCount,
  extraContributions,
}) => {
  const [ledgersMap, setLedgersMap] = useState<Record<string, MonthlyLedger>>({});
  const [loading, setLoading] = useState(false);

  const sixMonthKeys = useMemo(() => {
    return [-5, -4, -3, -2, -1, 0].map((offset) => shiftMonthKey(monthKey, offset));
  }, [monthKey]);

  useEffect(() => {
    let active = true;
    const pastKeys = sixMonthKeys.slice(0, 5);
    setLoading(true);
    fetchLedgersForMonths(pastKeys)
      .then((res) => {
        if (active) {
          setLedgersMap(res);
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [sixMonthKeys]);

  const extraByMonth = useMemo(() => {
    const map: Record<string, number> = {};
    for (const ex of extraContributions) {
      map[ex.monthKey] = (map[ex.monthKey] || 0) + ex.amount;
    }
    return map;
  }, [extraContributions]);

  const chartData: ChartPoint[] = useMemo(() => {
    return sixMonthKeys.map((mk) => {
      const isSelected = mk === monthKey;
      const ledger = ledgersMap[mk];
      const regular = isSelected
        ? currentMonthRegularCollected
        : ledger?.totalCollected ?? 0;
      const paidCount = isSelected
        ? currentMonthPaidCount
        : ledger?.paidCount ?? 0;
      const extra = extraByMonth[mk] || 0;
      return {
        monthKey: mk,
        shortLabel: formatShortMonth(mk),
        fullLabel: formatMonthLabel(mk),
        regular,
        extra,
        total: regular + extra,
        paidCount,
      };
    });
  }, [
    sixMonthKeys,
    monthKey,
    ledgersMap,
    currentMonthRegularCollected,
    currentMonthPaidCount,
    extraByMonth,
  ]);

  const sixMonthTotal = useMemo(
    () => chartData.reduce((sum, pt) => sum + pt.total, 0),
    [chartData]
  );

  const activeMonthsCount = useMemo(
    () => chartData.filter((pt) => pt.total > 0).length || 1,
    [chartData]
  );

  const averagePerActiveMonth = Math.round(sixMonthTotal / activeMonthsCount);

  return (
    <section className="bg-white border border-slate-200 rounded-2xl p-4 sm:p-5 space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div className="w-9 h-9 rounded-xl bg-teal-50 text-teal-700 flex items-center justify-center shrink-0">
            <TrendingUp className="w-4 h-4" />
          </div>
          <div>
            <h3 className="text-sm sm:text-base font-bold text-slate-900">
              છેલ્લા ૬ મહિનાની આવકનો ટ્રેન્ડ
            </h3>
            <p className="text-xs text-slate-500">
              {chartData[0]?.fullLabel} થી {chartData[chartData.length - 1]?.fullLabel} સુધીનું કુલ કલેક્શન
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 sm:gap-3">
          <div className="bg-slate-50 border border-slate-200 rounded-xl px-3 py-1.5">
            <p className="text-[10px] text-slate-500">૬ મહિનાનો કુલ જમા</p>
            <p className="text-xs sm:text-sm font-bold font-mono tabular-nums text-teal-800">
              {formatINR(sixMonthTotal)}
            </p>
          </div>
          <div className="bg-slate-50 border border-slate-200 rounded-xl px-3 py-1.5">
            <p className="text-[10px] text-slate-500">માસિક સરેરાશ</p>
            <p className="text-xs sm:text-sm font-bold font-mono tabular-nums text-slate-800">
              {formatINR(averagePerActiveMonth)}
            </p>
          </div>
        </div>
      </div>

      <div className="w-full h-[240px] sm:h-[260px] relative">
        {loading && (
          <div className="absolute top-1 right-2 text-[11px] text-slate-400 z-10">
            ડેટા લોડ થાય છે...
          </div>
        )}
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={chartData} margin={{ top: 8, right: 8, left: -8, bottom: 0 }}>
            <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#E2E8F0" />
            <XAxis
              dataKey="shortLabel"
              tick={{ fill: '#475569', fontSize: 11 }}
              axisLine={{ stroke: '#CBD5E1' }}
              tickLine={false}
            />
            <YAxis
              tickFormatter={formatYAxisCompact}
              tick={{ fill: '#64748B', fontSize: 11 }}
              axisLine={false}
              tickLine={false}
              width={54}
            />
            <Tooltip
              cursor={{ fill: '#F1F5F9' }}
              content={({ active, payload }) => {
                if (!active || !payload || payload.length === 0) return null;
                const pt = payload[0].payload as ChartPoint;
                return (
                  <div className="bg-white border border-slate-200 rounded-xl shadow-lg p-3 text-xs space-y-1.5 min-w-[190px]">
                    <p className="font-bold text-slate-900 border-b border-slate-100 pb-1">
                      {pt.fullLabel}
                    </p>
                    <div className="flex items-center justify-between gap-4">
                      <span className="text-slate-600">માસિક ફાળો:</span>
                      <span className="font-mono font-semibold text-teal-700">
                        {formatINR(pt.regular)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between gap-4">
                      <span className="text-slate-600">વધારાનો / ઉત્સવ:</span>
                      <span className="font-mono font-semibold text-amber-700">
                        {formatINR(pt.extra)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between gap-4 pt-1 border-t border-slate-100">
                      <span className="font-semibold text-slate-800">કુલ જમા:</span>
                      <span className="font-mono font-bold text-slate-900">
                        {formatINR(pt.total)}
                      </span>
                    </div>
                    <p className="text-[11px] text-slate-500 pt-0.5">
                      ભરાયેલા મકાન: <span className="font-mono font-semibold">{pt.paidCount} / 30</span>
                    </p>
                  </div>
                );
              }}
            />
            <Legend
              wrapperStyle={{ fontSize: '12px', paddingTop: '6px' }}
              iconType="circle"
              iconSize={8}
            />
            <Bar
              dataKey="regular"
              name="માસિક ફાળો"
              stackId="collection"
              fill="#0F766E"
              radius={[0, 0, 4, 4]}
              maxBarSize={42}
            />
            <Bar
              dataKey="extra"
              name="વધારાનો / ઉત્સવ ફાળો"
              stackId="collection"
              fill="#D97706"
              radius={[6, 6, 0, 0]}
              maxBarSize={42}
            />
          </BarChart>
        </ResponsiveContainer>
      </div>
    </section>
  );
};
