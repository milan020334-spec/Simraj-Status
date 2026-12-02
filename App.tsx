import React, { useEffect, useMemo, useState } from 'react';
import { onAuthStateChanged, signOut, User } from 'firebase/auth';
import {
  collection,
  doc,
  onSnapshot,
  query,
  where,
} from 'firebase/firestore';
import {
  Building2,
  ClipboardList,
  Eye,
  Home,
  LogOut,
  ReceiptIndianRupee,
  Settings,
  ShieldCheck,
  User as UserIcon,
} from 'lucide-react';
import { auth, db, handleFirestoreError, OperationType } from './firebase';
import {
  AdminRole,
  Contribution,
  Expense,
  ExtraContribution,
  getCurrentMonthKey,
  House,
  HouseContact,
  MonthlyLedger,
  PaymentRequest,
  Society,
  UserProfile,
} from './types';
import {
  checkIsAdmin,
  ensureUserProfile,
} from './services/firestoreService';
import { ErrorBoundary } from './components/ErrorBoundary';
import { SignInView } from './components/SignInView';
import { BootstrapSocietyCard } from './components/BootstrapSocietyCard';
import { MonthlyCollectionView } from './components/MonthlyCollectionView';
import { HousesDirectoryView } from './components/HousesDirectoryView';
import { ExpensesView } from './components/ExpensesView';
import { SettingsAndRequestsView } from './components/SettingsAndRequestsView';

type ActiveTab = 'monthly' | 'houses' | 'expenses' | 'settings';

function MainApp() {
  const [authReady, setAuthReady] = useState(false);
  const [user, setUser] = useState<User | null>(null);
  const [isAdmin, setIsAdmin] = useState(false);
  const [previewAsUser, setPreviewAsUser] = useState(false);
  const [userProfile, setUserProfile] = useState<UserProfile | null>(null);

  const [activeTab, setActiveTab] = useState<ActiveTab>('monthly');
  const [monthKey, setMonthKey] = useState<string>(getCurrentMonthKey());
  const [toast, setToast] = useState<string>('');

  // Firestore synced state
  const [societyLoaded, setSocietyLoaded] = useState(false);
  const [society, setSociety] = useState<Society | null>(null);
  const [houses, setHouses] = useState<House[]>([]);
  const [houseContacts, setHouseContacts] = useState<Record<string, HouseContact>>({});
  const [contributionsByHouseId, setContributionsByHouseId] = useState<Record<string, Contribution>>({});
  const [myContributions, setMyContributions] = useState<Contribution[]>([]);
  const [monthlyLedger, setMonthlyLedger] = useState<MonthlyLedger | null>(null);
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [extraContributions, setExtraContributions] = useState<ExtraContribution[]>([]);
  const [paymentRequests, setPaymentRequests] = useState<PaymentRequest[]>([]);
  const [allUsers, setAllUsers] = useState<UserProfile[]>([]);
  const [adminRoles, setAdminRoles] = useState<Record<string, AdminRole>>({});
  const [refreshTick, setRefreshTick] = useState(0);
  const [logoFailed, setLogoFailed] = useState(false);

  const showToast = (msg: string) => {
    setToast(msg);
    setTimeout(() => setToast(''), 3500);
  };

  // Auth listener
  useEffect(() => {
    const unsub = onAuthStateChanged(auth, async (u) => {
      setUser(u);
      if (u) {
        try {
          const [prof, adminFlag] = await Promise.all([
            ensureUserProfile(u),
            checkIsAdmin(u),
          ]);
          setUserProfile(prof);
          setIsAdmin(adminFlag);
        } catch (err) {
          console.error(err);
        }
      } else {
        setUserProfile(null);
        setIsAdmin(false);
        setPreviewAsUser(false);
      }
      setAuthReady(true);
    });
    return () => unsub();
  }, []);

  // Core Firestore listeners (only after auth is ready and user signed in)
  useEffect(() => {
    if (!authReady || !user) return;

    const unsubs: (() => void)[] = [];

    // 1. Society config
    unsubs.push(
      onSnapshot(
        doc(db, 'societies', 'main'),
        (snap) => {
          setSociety(snap.exists() ? (snap.data() as Society) : null);
          setSocietyLoaded(true);
        },
        (error) => handleFirestoreError(error, OperationType.GET, 'societies/main')
      )
    );

    // 2. Own UserProfile live updates
    unsubs.push(
      onSnapshot(
        doc(db, 'users', user.uid),
        (snap) => {
          if (snap.exists()) setUserProfile(snap.data() as UserProfile);
        },
        (error) => handleFirestoreError(error, OperationType.GET, `users/${user.uid}`)
      )
    );

    // 3. Monthly Ledger (non-PII transparency board for all 30 houses)
    unsubs.push(
      onSnapshot(
        doc(db, 'monthlyLedgers', monthKey),
        (snap) => {
          setMonthlyLedger(snap.exists() ? (snap.data() as MonthlyLedger) : null);
        },
        (error) => handleFirestoreError(error, OperationType.GET, `monthlyLedgers/${monthKey}`)
      )
    );

    // 4. Society Expenses (visibility == 'society')
    unsubs.push(
      onSnapshot(
        query(collection(db, 'expenses'), where('visibility', '==', 'society')),
        (snap) => {
          const list: Expense[] = [];
          snap.forEach((d) => list.push(d.data() as Expense));
          list.sort((a, b) => (b.expenseDate || '').localeCompare(a.expenseDate || ''));
          setExpenses(list);
        },
        (error) => handleFirestoreError(error, OperationType.LIST, 'expenses')
      )
    );

    // 5. Extra Contributions & Other Custom Amounts (visibility == 'society')
    unsubs.push(
      onSnapshot(
        query(collection(db, 'extraContributions'), where('visibility', '==', 'society')),
        (snap) => {
          const list: ExtraContribution[] = [];
          snap.forEach((d) => list.push(d.data() as ExtraContribution));
          list.sort((a, b) => (b.entryDate || '').localeCompare(a.entryDate || ''));
          setExtraContributions(list);
        },
        (error) => handleFirestoreError(error, OperationType.LIST, 'extraContributions')
      )
    );

    if (isAdmin) {
      // Admin listeners
      unsubs.push(
        onSnapshot(
          collection(db, 'houses'),
          (snap) => {
            const list: House[] = [];
            snap.forEach((d) => list.push(d.data() as House));
            list.sort((a, b) => a.houseNumber - b.houseNumber);
            setHouses(list);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'houses')
        )
      );

      unsubs.push(
        onSnapshot(
          query(collection(db, 'contributions'), where('monthKey', '==', monthKey)),
          (snap) => {
            const map: Record<string, Contribution> = {};
            snap.forEach((d) => {
              const c = d.data() as Contribution;
              map[c.houseId] = c;
            });
            setContributionsByHouseId(map);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, `contributions (${monthKey})`)
        )
      );

      unsubs.push(
        onSnapshot(
          collection(db, 'paymentRequests'),
          (snap) => {
            const list: PaymentRequest[] = [];
            snap.forEach((d) => list.push(d.data() as PaymentRequest));
            list.sort((a, b) => (a.status === 'pending' ? -1 : 1) - (b.status === 'pending' ? -1 : 1));
            setPaymentRequests(list);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'paymentRequests')
        )
      );

      unsubs.push(
        onSnapshot(
          collection(db, 'users'),
          (snap) => {
            const list: UserProfile[] = [];
            snap.forEach((d) => list.push(d.data() as UserProfile));
            setAllUsers(list);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'users')
        )
      );

      unsubs.push(
        onSnapshot(
          collection(db, 'admins'),
          (snap) => {
            const map: Record<string, AdminRole> = {};
            snap.forEach((d) => {
              map[d.id] = d.data() as AdminRole;
            });
            setAdminRoles(map);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'admins')
        )
      );

      unsubs.push(
        onSnapshot(
          collection(db, 'houseContacts'),
          (snap) => {
            const map: Record<string, HouseContact> = {};
            snap.forEach((d) => {
              map[d.id] = d.data() as HouseContact;
            });
            setHouseContacts(map);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'houseContacts')
        )
      );
    } else {
      // Normal user scoped listeners (strictly filtered by uid to match security rules)
      unsubs.push(
        onSnapshot(
          query(collection(db, 'contributions'), where('memberUid', '==', user.uid)),
          (snap) => {
            const list: Contribution[] = [];
            snap.forEach((d) => list.push(d.data() as Contribution));
            list.sort((a, b) => b.monthKey.localeCompare(a.monthKey));
            setMyContributions(list);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'contributions (my)')
        )
      );

      unsubs.push(
        onSnapshot(
          query(collection(db, 'paymentRequests'), where('requesterUid', '==', user.uid)),
          (snap) => {
            const list: PaymentRequest[] = [];
            snap.forEach((d) => list.push(d.data() as PaymentRequest));
            setPaymentRequests(list);
          },
          (error) => handleFirestoreError(error, OperationType.LIST, 'paymentRequests (my)')
        )
      );
    }

    return () => {
      unsubs.forEach((fn) => fn());
    };
  }, [authReady, user, isAdmin, monthKey, refreshTick]);

  const effectiveAdminView = isAdmin && !previewAsUser;
  const pendingRequestCount = useMemo(
    () => paymentRequests.filter((r) => r.status === 'pending').length,
    [paymentRequests]
  );

  if (!authReady) {
    return (
      <div className="min-h-screen bg-slate-50 flex items-center justify-center p-6">
        <p className="text-sm font-medium text-slate-600">એપ્લિકેશન લોડ થઈ રહી છે...</p>
      </div>
    );
  }

  if (!user) {
    return <SignInView />;
  }

  return (
    <div className="min-h-screen bg-slate-50 pb-20 lg:pb-10">
      {/* Desktop Top Bar (3-zone contract) + Compact Mobile Header */}
      <header className="bg-white border-b border-slate-200 no-print">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-14 lg:h-16 flex items-center justify-between gap-3 lg:gap-8">
          {/* Zone 1: Single-line brand lockup with uploaded photo + title */}
          <button
            type="button"
            onClick={() => setActiveTab('monthly')}
            className="min-w-0 text-base sm:text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap shrink-0 flex items-center gap-2.5 cursor-pointer"
          >
            {!logoFailed ? (
              <img
                src="/assets/aistudio/image_23af1a46.png"
                alt="સોસાયટી લોગો"
                referrerPolicy="no-referrer"
                onError={() => setLogoFailed(true)}
                className="h-8 sm:h-9 w-auto rounded-lg object-contain shrink-0"
              />
            ) : (
              <Building2 className="w-5 h-5 text-teal-700 shrink-0" />
            )}
            <span className="truncate max-w-[145px] sm:max-w-xs lg:max-w-none">
              {society?.name || 'ઘર ફાળો · ૩૦ મકાન'}
            </span>
          </button>

          {/* Zone 2: Desktop Single-line Nav Links */}
          <nav className="hidden lg:flex items-center gap-6 text-sm font-medium text-slate-600">
            <button
              type="button"
              onClick={() => setActiveTab('monthly')}
              className={`py-2 whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                activeTab === 'monthly'
                  ? 'text-teal-700 font-semibold border-b-2 border-teal-700'
                  : 'hover:text-slate-900'
              }`}
            >
              મહિનાનો ફાળો
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('houses')}
              className={`py-2 whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                activeTab === 'houses'
                  ? 'text-teal-700 font-semibold border-b-2 border-teal-700'
                  : 'hover:text-slate-900'
              }`}
            >
              ૩૦ મકાન
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('expenses')}
              className={`py-2 whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                activeTab === 'expenses'
                  ? 'text-teal-700 font-semibold border-b-2 border-teal-700'
                  : 'hover:text-slate-900'
              }`}
            >
              ખર્ચ અને હિસાબ
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('settings')}
              className={`py-2 whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                activeTab === 'settings'
                  ? 'text-teal-700 font-semibold border-b-2 border-teal-700'
                  : 'hover:text-slate-900'
              }`}
            >
              {effectiveAdminView ? `વિનંતી અને સેટિંગ્સ${pendingRequestCount > 0 ? ` (${pendingRequestCount})` : ''}` : 'ફાળો મોકલો'}
            </button>
          </nav>

          {/* Zone 3: Single Primary Action (Sign Out) */}
          <div className="shrink-0">
            <button
              type="button"
              onClick={() => signOut(auth)}
              className="min-h-[40px] px-3.5 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-xs sm:text-sm font-medium text-slate-700 inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <LogOut className="w-4 h-4" />
              <span>લૉગઆઉટ</span>
            </button>
          </div>
        </div>
      </header>

      {/* Main Content Container */}
      <main className="max-w-7xl mx-auto px-4 sm:px-6 py-5 sm:py-6 space-y-5">
        {/* Workspace Role Toolbar (placed below header per Top Bar Contract) */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 no-print">
          <div className="flex items-center gap-2 text-xs sm:text-sm text-slate-600">
            {effectiveAdminView ? (
              <ShieldCheck className="w-4 h-4 text-teal-700 shrink-0" />
            ) : (
              <UserIcon className="w-4 h-4 text-slate-500 shrink-0" />
            )}
            <span className="font-semibold text-slate-900">{userProfile?.displayName || user.displayName}</span>
            <span aria-hidden="true">·</span>
            <span>{effectiveAdminView ? 'એડમિન (Admin)' : 'સામાન્ય યુઝર (Member)'}</span>
          </div>

          {isAdmin && (
            <div className="inline-flex items-center gap-1 p-1 bg-slate-200/70 rounded-xl self-start">
              <button
                type="button"
                onClick={() => setPreviewAsUser(false)}
                className={`min-h-[36px] px-3 py-1 rounded-lg text-xs font-medium whitespace-nowrap transition-colors cursor-pointer ${
                  !previewAsUser ? 'bg-white text-teal-800 shadow-sm' : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                એડમિન મોડ
              </button>
              <button
                type="button"
                onClick={() => setPreviewAsUser(true)}
                className={`min-h-[36px] px-3 py-1 rounded-lg text-xs font-medium inline-flex items-center gap-1.5 whitespace-nowrap transition-colors cursor-pointer ${
                  previewAsUser ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                <Eye className="w-3.5 h-3.5" />
                નોર્મલ યુઝર પ્રિવ્યુ
              </button>
            </div>
          )}
        </div>

        {/* Society Bootstrap Gate */}
        {!societyLoaded ? (
          <div className="bg-white border border-slate-200 rounded-2xl p-8 text-center text-sm text-slate-500">
            સોસાયટીનો ડેટા લોડ થઈ રહ્યો છે...
          </div>
        ) : !society ? (
          isAdmin ? (
            <BootstrapSocietyCard
              adminUid={user.uid}
              onComplete={() => {
                setRefreshTick((t) => t + 1);
                showToast('૩૦ મકાનોનો ડેટાબેઝ સફળતાપૂર્વક બની ગયો!');
              }}
            />
          ) : (
            <div className="max-w-lg mx-auto my-8 bg-white border border-slate-200 rounded-2xl p-6 text-center space-y-2">
              <h2 className="text-base font-bold text-slate-900">સોસાયટી સેટઅપ બાકી છે</h2>
              <p className="text-sm text-slate-600">
                સોસાયટી એડમિન દ્વારા ૩૦ મકાનોનો ડેટાબેઝ શરૂ કરવામાં આવે પછી અહીં બધી વિગતો દેખાશે.
              </p>
            </div>
          )
        ) : (
          <>
            {activeTab === 'monthly' && (
              <MonthlyCollectionView
                isAdminView={effectiveAdminView}
                isRealAdmin={isAdmin}
                userUid={user.uid}
                userName={userProfile?.displayName || user.displayName || 'સભ્ય'}
                linkedHouseNumber={userProfile?.linkedHouseNumber || 0}
                society={society}
                monthKey={monthKey}
                onChangeMonth={setMonthKey}
                houses={houses}
                houseContacts={houseContacts}
                contributionsByHouseId={contributionsByHouseId}
                monthlyLedger={monthlyLedger}
                expenses={expenses}
                extraContributions={extraContributions}
                onNotify={showToast}
              />
            )}

            {activeTab === 'houses' && (
              <HousesDirectoryView
                isAdminView={effectiveAdminView}
                userUid={user.uid}
                userProfile={userProfile}
                society={society}
                monthKey={monthKey}
                houses={houses}
                houseContacts={houseContacts}
                contributionsByHouseId={contributionsByHouseId}
                monthlyLedger={monthlyLedger}
                allUsers={allUsers}
                myContributions={myContributions}
                onNotify={showToast}
              />
            )}

            {activeTab === 'expenses' && (
              <ExpensesView
                isAdminView={effectiveAdminView}
                isRealAdmin={isAdmin}
                userUid={user.uid}
                society={society}
                monthKey={monthKey}
                houses={houses}
                contributionsByHouseId={contributionsByHouseId}
                monthlyLedger={monthlyLedger}
                expenses={expenses}
                extraContributions={extraContributions}
                onNotify={showToast}
              />
            )}

            {activeTab === 'settings' && (
              <SettingsAndRequestsView
                isAdminView={effectiveAdminView}
                userUid={user.uid}
                userName={userProfile?.displayName || user.displayName || 'સભ્ય'}
                linkedHouseNumber={userProfile?.linkedHouseNumber || 0}
                society={society}
                monthKey={monthKey}
                houses={houses}
                contributionsByHouseId={contributionsByHouseId}
                paymentRequests={paymentRequests}
                allUsers={allUsers}
                adminRoles={adminRoles}
                onNotify={showToast}
              />
            )}
          </>
        )}
      </main>

      {/* Mobile Fixed Bottom Tab Bar (< 15% viewport height) */}
      <nav
        aria-label="મુખ્ય મેનુ"
        className="lg:hidden fixed bottom-0 left-0 right-0 z-40 bg-white/95 backdrop-blur-md border-t border-slate-200 no-print"
      >
        <div className="grid grid-cols-4 h-16">
          <button
            type="button"
            onClick={() => setActiveTab('monthly')}
            className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium cursor-pointer ${
              activeTab === 'monthly' ? 'text-teal-700 font-semibold' : 'text-slate-500'
            }`}
          >
            <ClipboardList className="w-5 h-5" />
            <span>ફાળો</span>
          </button>

          <button
            type="button"
            onClick={() => setActiveTab('houses')}
            className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium cursor-pointer ${
              activeTab === 'houses' ? 'text-teal-700 font-semibold' : 'text-slate-500'
            }`}
          >
            <Home className="w-5 h-5" />
            <span>૩૦ મકાન</span>
          </button>

          <button
            type="button"
            onClick={() => setActiveTab('expenses')}
            className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium cursor-pointer ${
              activeTab === 'expenses' ? 'text-teal-700 font-semibold' : 'text-slate-500'
            }`}
          >
            <ReceiptIndianRupee className="w-5 h-5" />
            <span>ખર્ચ</span>
          </button>

          <button
            type="button"
            onClick={() => setActiveTab('settings')}
            className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium relative cursor-pointer ${
              activeTab === 'settings' ? 'text-teal-700 font-semibold' : 'text-slate-500'
            }`}
          >
            <Settings className="w-5 h-5" />
            <span>
              {effectiveAdminView
                ? `સેટિંગ્સ${pendingRequestCount > 0 ? ` (${pendingRequestCount})` : ''}`
                : 'વિનંતી'}
            </span>
          </button>
        </div>
      </nav>

      {/* Non-intrusive Toast Notification */}
      {toast && (
        <div className="fixed bottom-20 lg:bottom-6 left-1/2 -translate-x-1/2 z-50 bg-slate-900 text-white text-xs sm:text-sm font-medium px-4 py-2.5 rounded-xl shadow-lg max-w-[90vw] text-center">
          {toast}
        </div>
      )}
    </div>
  );
}

export default function App() {
  return (
    <ErrorBoundary>
      <MainApp />
    </ErrorBoundary>
  );
}
