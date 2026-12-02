import React from 'react';
import { AlertTriangle, RotateCcw } from 'lucide-react';

interface State {
  hasError: boolean;
  message: string;
}

export class ErrorBoundary extends React.Component<{ children: React.ReactNode }, State> {
  constructor(props: { children: React.ReactNode }) {
    super(props);
    this.state = { hasError: false, message: '' };
  }

  static getDerivedStateFromError(error: Error): State {
    return {
      hasError: true,
      message: error?.message || 'અણધારી ભૂલ આવી છે.',
    };
  }

  componentDidCatch(error: Error, info: React.ErrorInfo) {
    console.error('App ErrorBoundary caught:', error, info);
  }

  render() {
    if (this.state.hasError) {
      let friendly = 'ડેટાબેઝ સાથે જોડાણમાં કે પરવાનગીમાં ભૂલ આવી છે.';
      if (this.state.message.includes('Quota exceeded')) {
        friendly = 'દૈનિક ડેટાબેઝ લિમિટ પૂરી થઈ ગઈ છે. કૃપા કરીને કાલે ફરી પ્રયાસ કરો.';
      } else if (this.state.message.includes('Missing or insufficient permissions')) {
        friendly = 'તમને આ ક્રિયા કરવાની પરવાનગી નથી (Permission Denied).';
      }
      return (
        <div className="min-h-screen bg-slate-50 flex items-center justify-center p-6">
          <div className="max-w-md w-full bg-white border border-slate-200 rounded-2xl p-6 text-center space-y-4">
            <div className="w-12 h-12 rounded-xl bg-amber-50 text-amber-700 mx-auto flex items-center justify-center">
              <AlertTriangle className="w-6 h-6" />
            </div>
            <h2 className="text-lg font-bold text-slate-900">એપ્લિકેશનમાં સમસ્યા આવી</h2>
            <p className="text-sm text-slate-600">{friendly}</p>
            <button
              type="button"
              onClick={() => window.location.reload()}
              className="w-full min-h-[44px] inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl bg-teal-700 text-white text-sm font-medium hover:bg-teal-800 transition-colors"
            >
              <RotateCcw className="w-4 h-4" />
              ફરી લોડ કરો
            </button>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
