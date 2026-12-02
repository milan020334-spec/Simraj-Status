import React, { useState } from 'react';
import { signInWithPopup } from 'firebase/auth';
import { Building2, CheckCircle2, LogIn, ShieldCheck, Users } from 'lucide-react';
import { auth, googleProvider } from '../firebase';

export const SignInView: React.FC = () => {
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [imgFailed, setImgFailed] = useState(false);
  const [logoFailed, setLogoFailed] = useState(false);

  const handleGoogleSignIn = async () => {
    setLoading(true);
    setErrorMsg('');
    try {
      await signInWithPopup(auth, googleProvider);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'લૉગિન કરવામાં મુશ્કેલી આવી.';
      if (!msg.includes('popup-closed-by-user')) {
        setErrorMsg('Google લૉગિન પૂર્ણ થઈ શક્યું નથી. કૃપા કરીને ફરી પ્રયાસ કરો.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col justify-center p-4 sm:p-8 lg:p-12">
      <div className="max-w-5xl w-full mx-auto bg-white border border-slate-200 rounded-3xl overflow-hidden grid grid-cols-1 lg:grid-cols-12 items-stretch">
        {/* Left Visual Column */}
        <div className="lg:col-span-6 relative min-h-[220px] lg:min-h-[520px] bg-teal-900">
          {!imgFailed ? (
            <img
              src="/src/assets/images/society_courtyard_banner_1796040746424.jpg"
              alt="૩૦ મકાન સોસાયટીનો મુખ્ય રસ્તો"
              referrerPolicy="no-referrer"
              onError={() => setImgFailed(true)}
              className="w-full h-full object-cover"
            />
          ) : (
            <div className="w-full h-full bg-gradient-to-br from-teal-800 to-slate-900 flex flex-col items-center justify-center p-8 text-white">
              <Building2 className="w-12 h-12 text-teal-200 mb-3" />
              <p className="text-lg font-semibold">૩૦ મકાન સોસાયટી</p>
            </div>
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-slate-950/85 via-slate-950/35 to-transparent flex flex-col justify-end p-6 sm:p-8">
            <p className="text-xs font-medium text-teal-200 tracking-wide mb-2">
              ડિજિટલ સોસાયટી રજિસ્ટર · ૩૦ મકાન
            </p>
            <h2 className="text-xl sm:text-2xl font-bold text-white leading-snug max-w-md [text-wrap:balance]">
              મહિનાના ફાળાનો પારદર્શક હિસાબ અને રસીદ
            </h2>
          </div>
        </div>

        {/* Right Sign-in Column */}
        <div className="lg:col-span-6 p-6 sm:p-10 flex flex-col justify-between gap-8">
          <div className="space-y-6">
            <div>
              <div className="flex items-center gap-3 mb-3">
                {!logoFailed ? (
                  <img
                    src="/assets/aistudio/image_23af1a46.png"
                    alt="સોસાયટી લોગો"
                    referrerPolicy="no-referrer"
                    onError={() => setLogoFailed(true)}
                    className="h-10 sm:h-11 w-auto rounded-xl object-contain shrink-0"
                  />
                ) : (
                  <Building2 className="w-6 h-6 text-teal-700 shrink-0" />
                )}
                <span className="text-sm font-semibold text-teal-700">ઘર ફાળો · ૩૦ મકાન</span>
              </div>
              <h1 className="text-2xl sm:text-3xl font-bold text-slate-900 tracking-tight [text-wrap:balance]">
                સોસાયટી મેઈન્ટેનન્સ એપ્લિકેશન
              </h1>
              <p className="text-sm sm:text-base text-slate-600 mt-2 leading-relaxed">
                ૩૦ મકાનોના માસિક ફાળા, બાકી યાદી, સોસાયટી ખર્ચ અને ડિજિટલ રસીદની સંપૂર્ણ વ્યવસ્થા.
              </p>
            </div>

            <div className="space-y-4 pt-2 border-t border-slate-100">
              <div className="flex items-start gap-3">
                <div className="w-9 h-9 rounded-xl bg-teal-50 text-teal-700 flex items-center justify-center shrink-0">
                  <ShieldCheck className="w-5 h-5" />
                </div>
                <div>
                  <p className="text-sm font-semibold text-slate-900">એડમિન (Admin) કંટ્રોલ</p>
                  <p className="text-xs text-slate-600 mt-0.5">
                    ૧ ટચમાં ફાળો જમા કરો, મકાન મુજબ ફી નક્કી કરો, ખર્ચ ઉમેરો અને સભ્યની વિનંતી મંજૂર કરો.
                  </p>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <div className="w-9 h-9 rounded-xl bg-slate-100 text-slate-700 flex items-center justify-center shrink-0">
                  <Users className="w-5 h-5" />
                </div>
                <div>
                  <p className="text-sm font-semibold text-slate-900">સામાન્ય સભ્ય (Normal User)</p>
                  <p className="text-xs text-slate-600 mt-0.5">
                    દરેક મહિનાની ૩૦ મકાનોની સ્થિતિ, પોતાની રસીદ અને સોસાયટી ખર્ચનો હિસાબ જુઓ.
                  </p>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <div className="w-9 h-9 rounded-xl bg-slate-100 text-slate-700 flex items-center justify-center shrink-0">
                  <CheckCircle2 className="w-5 h-5" />
                </div>
                <div>
                  <p className="text-sm font-semibold text-slate-900">સુરક્ષિત ક્લાઉડ ડેટાબેઝ</p>
                  <p className="text-xs text-slate-600 mt-0.5">
                    તમારો બધો ડેટા Firebase Firestore માં રીઅલ-ટાઇમ સુરક્ષિત રહે છે.
                  </p>
                </div>
              </div>
            </div>
          </div>

          <div className="space-y-3">
            {errorMsg && (
              <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-xs text-red-700">
                {errorMsg}
              </div>
            )}

            <button
              type="button"
              onClick={handleGoogleSignIn}
              disabled={loading}
              className="w-full min-h-[48px] px-5 py-3 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:opacity-60 text-white font-semibold text-sm flex items-center justify-center gap-2.5 transition-colors cursor-pointer"
            >
              <LogIn className="w-4 h-4" />
              <span>{loading ? 'લૉગિન થઈ રહ્યું છે...' : 'Google એકાઉન્ટથી લૉગિન કરો'}</span>
            </button>
            <p className="text-xs text-slate-500 text-center">
              પ્રથમ વખત એડમિન તરીકે લૉગિન કર્યા પછી ૩૦ મકાનોનો ડેટાબેઝ સેટ કરી શકાશે.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
};
