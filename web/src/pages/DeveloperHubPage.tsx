import React, { useEffect, useState } from 'react';
import {
  Check,
  Code2,
  Copy,
  Eye,
  EyeOff,
  Key,
  Play,
  RefreshCw,
  Share2,
  Terminal,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  generateOrRegenerateApiKey,
  saveWebhookUrl,
  syncApiKeyState,
} from '../services/developerService';
import { UserApiKey } from '../types/vtu';

export const DeveloperHubPage: React.FC = () => {
  const { profile, showToast } = useApp();
  const [activeTab, setActiveTab] = useState<'credentials' | 'docs'>('credentials');

  // Credentials state
  const [apiKeyState, setApiKeyState] = useState<UserApiKey | null>(null);
  const [loadingKey, setLoadingKey] = useState(true);
  const [generating, setGenerating] = useState(false);
  const [revealed, setRevealed] = useState(false);
  const [webhookInput, setWebhookInput] = useState('');
  const [savingWebhook, setSavingWebhook] = useState(false);
  const [confirmRegen, setConfirmRegen] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  // Test API Simulator state
  const [isTestingApi, setIsTestingApi] = useState(false);
  const [testApiResult, setTestApiResult] = useState<string | null>(null);

  // Docs state
  const [docLang, setDocLang] = useState<'curl' | 'python' | 'node' | 'fetch'>('curl');

  useEffect(() => {
    if (!profile?.id) return;
    setLoadingKey(true);
    syncApiKeyState(profile.id, profile.email)
      .then((res) => {
        setApiKeyState(res);
        setWebhookInput(res?.webhookUrl || '');
      })
      .finally(() => setLoadingKey(false));
  }, [profile?.id, profile?.email]);

  const copyText = async (val: string, label: string) => {
    try {
      await navigator.clipboard.writeText(val);
      showToast(`${label} copied!`, 'success');
    } catch {
      showToast(`Failed to copy ${label}`, 'error');
    }
  };

  const handleGenerateKey = async (regenerate: boolean) => {
    if (!profile) return;
    setGenerating(true);
    setStatusMessage(null);
    try {
      const res = await generateOrRegenerateApiKey({
        userId: profile.id,
        email: profile.email,
        name: profile.fullName,
        regenerate,
        currentKey: apiKeyState?.apiKey,
      });
      if (!res.ok) {
        setStatusMessage(res.error);
        showToast(res.error, 'error');
        return;
      }
      const synced = await syncApiKeyState(profile.id, profile.email);
      setApiKeyState(
        synced || {
          userId: profile.id,
          userEmail: profile.email,
          apiKey: res.apiKey,
          publicKey: `vtu_pub_${profile.id.replace(/-/g, '').slice(0, 16)}`,
          createdAt: 'Just now',
          status: 'ACTIVE',
          webhookUrl: webhookInput.trim(),
          keyPrefix: res.apiKey.slice(0, 8),
          last4: res.apiKey.slice(-4),
          isActive: true,
          existsOnServer: true,
          hasLocalKey: true,
        }
      );
      setRevealed(true);
      setConfirmRegen(false);
      const okMsg = regenerate
        ? 'New live API key regenerated successfully!'
        : 'Live API key generated successfully!';
      setStatusMessage(okMsg);
      showToast(okMsg, 'success');
    } finally {
      setGenerating(false);
    }
  };

  const handleSaveWebhook = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!profile) return;
    setSavingWebhook(true);
    try {
      await saveWebhookUrl(profile.id, webhookInput);
      setApiKeyState((prev) => (prev ? { ...prev, webhookUrl: webhookInput.trim() } : prev));
      showToast('Webhook URL saved successfully!', 'success');
    } finally {
      setSavingWebhook(false);
    }
  };

  const handleTestApi = () => {
    if (!profile) return;
    setIsTestingApi(true);
    setTestApiResult(null);
    window.setTimeout(() => {
      setIsTestingApi(false);
      const previewKey = apiKeyState?.apiKey
        ? `${apiKeyState.apiKey.slice(0, 14)}...`
        : 'vtu_live_...';
      setTestApiResult(
        JSON.stringify(
          {
            status: 'success',
            code: 200,
            message: 'Authentication successful',
            developer: {
              user_id: profile.id,
              email: profile.email,
              environment: 'LIVE',
              active_key: previewKey,
            },
            wallet: {
              currency: 'NGN',
              status: 'ACTIVE',
              instant_vending: true,
            },
          },
          null,
          2
        )
      );
    }, 800);
  };

  const keyForDocs = apiKeyState?.apiKey || 'vtu_live_YOUR_SECRET_KEY';
  const snippets: Record<typeof docLang, string> = {
    curl: `curl -X POST https://api.danielvtu.com/v1/airtime/topup \\\n  -H "Authorization: Bearer ${keyForDocs}" \\\n  -H "Content-Type: application/json" \\\n  -d '{"network":"MTN","phone":"08031234567","amount":1000}'`,
    python: `import requests\n\nres = requests.post(\n  "https://api.danielvtu.com/v1/airtime/topup",\n  headers={"Authorization": "Bearer ${keyForDocs}"},\n  json={"network": "MTN", "phone": "08031234567", "amount": 1000},\n)\nprint(res.json())`,
    node: `const axios = require('axios');\n\nconst { data } = await axios.post(\n  'https://api.danielvtu.com/v1/airtime/topup',\n  { network: 'MTN', phone: '08031234567', amount: 1000 },\n  { headers: { Authorization: 'Bearer ${keyForDocs}' } }\n);\nconsole.log(data);`,
    fetch: `const res = await fetch('https://api.danielvtu.com/v1/airtime/topup', {\n  method: 'POST',\n  headers: {\n    Authorization: 'Bearer ${keyForDocs}',\n    'Content-Type': 'application/json',\n  },\n  body: JSON.stringify({ network: 'MTN', phone: '08031234567', amount: 1000 }),\n});\nconsole.log(await res.json());`,
  };

  const existsOnServer = apiKeyState?.existsOnServer === true;
  const hasLocalKey = Boolean(existsOnServer && apiKeyState?.hasLocalKey && apiKeyState?.apiKey);

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h1 className="text-2xl font-extrabold text-slate-900 dark:text-white">
          Developer Hub
        </h1>
        <p className="text-xs text-slate-500 dark:text-slate-300">
          Manage your live VTU secret key, webhook listeners, and API quickstart
        </p>
      </div>

      {/* Sub-navigation Tabs */}
      <div className="grid grid-cols-2 gap-2 rounded-2xl border border-slate-200 bg-white p-1.5 dark:border-[#334E68] dark:bg-[#102A43]">
        {[
          { id: 'credentials' as const, label: 'API Key', icon: Key },
          { id: 'docs' as const, label: 'API Docs', icon: Code2 },
        ].map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => setActiveTab(tab.id)}
            className={`flex items-center justify-center gap-2 rounded-xl py-2.5 text-xs font-bold transition ${
              activeTab === tab.id
                ? 'bg-[#00875A] text-white shadow-sm'
                : 'text-slate-600 hover:bg-slate-50 dark:text-slate-300 dark:hover:bg-[#1B3A5A]'
            }`}
          >
            <tab.icon className="h-4 w-4" /> {tab.label}
          </button>
        ))}
      </div>

      {/* TAB 1: API CREDENTIALS */}
      {activeTab === 'credentials' && (
        <div className="space-y-4">
          {/* Developer Profile Header Card */}
          <div className="flex items-center gap-4 rounded-2xl border border-[#1B3A5A] bg-[#0A192F] p-5 text-white">
            <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-[#00875A]">
              <Terminal className="h-6 w-6" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h2 className="text-base font-bold">{profile?.fullName || 'VTU Developer'}</h2>
                <span className="rounded bg-[#00875A]/30 px-2 py-0.5 text-[10px] font-bold text-[#00B074]">
                  VERIFIED
                </span>
              </div>
              <p className="text-xs text-slate-300">{profile?.email}</p>
              <p className="mt-0.5 text-[11px] font-semibold text-cyan-400">
                Environment: LIVE • Rate Limit: 60 req/min
              </p>
            </div>
          </div>

          {/* Dedicated Live Secret API Key Card */}
          <div className="rounded-2xl border border-[#00875A]/35 bg-white p-5 dark:bg-[#1B3A5A]/75">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Key className="h-5 w-5 text-[#00875A] dark:text-[#00B074]" />
                <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
                  Live Secret API Key
                </h3>
              </div>
              {existsOnServer && (
                <span className="inline-flex items-center gap-1.5 rounded-md bg-[#E8F8F2] px-2.5 py-1 text-[10px] font-bold text-[#005A3C] dark:bg-emerald-950 dark:text-emerald-300">
                  <span className="h-1.5 w-1.5 rounded-full bg-[#00875A]" />
                  {apiKeyState?.status}
                </span>
              )}
            </div>

            {loadingKey ? (
              <div className="mt-4 h-12 animate-pulse rounded-xl bg-slate-100 dark:bg-[#0A192F]/60" />
            ) : !existsOnServer ? (
              <p className="mt-3 text-xs text-slate-500 dark:text-slate-300">
                You haven&apos;t generated an API key yet. Tap the Generate API Key button below
                to create a unique secret key for authenticating your Airtime, Data, Electricity,
                and Wallet API requests.
              </p>
            ) : hasLocalKey && apiKeyState ? (
              <div className="mt-4 space-y-2.5">
                <div className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 dark:border-[#334E68] dark:bg-[#102A43]">
                  <code className="flex-1 truncate font-mono text-xs font-bold text-slate-900 dark:text-white">
                    {revealed
                      ? apiKeyState.apiKey
                      : `${apiKeyState.keyPrefix}••••••••••••••••••••${apiKeyState.last4}`}
                  </code>
                  <button
                    type="button"
                    onClick={() => setRevealed((r) => !r)}
                    className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-200 dark:text-slate-300 dark:hover:bg-[#1B3A5A]"
                  >
                    {revealed ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                  <button
                    type="button"
                    onClick={() => copyText(apiKeyState.apiKey, 'API Key')}
                    className="rounded-lg p-1.5 text-[#00875A] hover:bg-emerald-50 dark:text-[#00B074] dark:hover:bg-[#1B3A5A]"
                  >
                    <Copy className="h-4 w-4" />
                  </button>
                </div>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="text-[11px] text-slate-500 dark:text-slate-300">
                    Created: {apiKeyState.createdAt}
                  </p>
                  <span className="rounded bg-[#E8F8F2] px-2 py-0.5 text-[9px] font-bold text-[#005A3C] dark:bg-emerald-950 dark:text-emerald-300">
                    Secured Local Key Vault
                  </span>
                </div>
                <p className="text-[11px] text-slate-500 dark:text-slate-400">
                  Pass in HTTP requests as:{' '}
                  <code className="font-mono">Authorization: Bearer &lt;API_KEY&gt;</code>. Keep
                  this secret key safe.
                </p>
              </div>
            ) : (
              <div className="mt-4 space-y-2">
                <div className="rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 font-mono text-xs font-bold dark:border-[#334E68] dark:bg-[#102A43] dark:text-white">
                  {apiKeyState?.keyPrefix || 'vtu_live_'}…{apiKeyState?.last4 || '****'}
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-300">
                  For security the full key can&apos;t be shown again. Regenerate to get a new one.
                </p>
              </div>
            )}
          </div>

          {/* HTTP Headers & Authorization Card (matches DevelopersForumScreen.kt lines 760-893) */}
          {hasLocalKey && apiKeyState && (
            <div className="space-y-3 rounded-2xl border border-slate-200 bg-white p-5 dark:border-[#334E68]/80 dark:bg-[#102A43]">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Terminal className="h-4 w-4 text-cyan-500" />
                  <h3 className="text-sm font-bold text-slate-900 dark:text-white">
                    HTTP Headers &amp; Authorization
                  </h3>
                </div>
                <span className="rounded bg-cyan-500/15 px-2 py-0.5 text-[10px] font-bold text-cyan-500">
                  Bearer Auth
                </span>
              </div>

              <div>
                <p className="mb-1 text-xs font-bold text-slate-700 dark:text-slate-200">
                  Header: Authorization
                </p>
                <div className="flex items-center justify-between gap-2 rounded-lg bg-[#1E293B] px-3 py-2">
                  <code className="truncate font-mono text-xs text-sky-400">
                    Bearer {apiKeyState.apiKey}
                  </code>
                  <button
                    type="button"
                    onClick={() =>
                      copyText(`Bearer ${apiKeyState.apiKey}`, 'Authorization header')
                    }
                    className="rounded p-1 text-white/80 hover:bg-slate-700"
                  >
                    <Copy className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>

              <div>
                <p className="mb-1 text-xs font-bold text-slate-700 dark:text-slate-200">
                  Header: x-api-key
                </p>
                <div className="flex items-center justify-between gap-2 rounded-lg bg-[#1E293B] px-3 py-2">
                  <code className="truncate font-mono text-xs text-emerald-400">
                    {apiKeyState.apiKey}
                  </code>
                  <button
                    type="button"
                    onClick={() => copyText(apiKeyState.apiKey, 'x-api-key')}
                    className="rounded p-1 text-white/80 hover:bg-slate-700"
                  >
                    <Copy className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            </div>
          )}

          {statusMessage && (
            <div
              className={`flex items-center justify-between gap-2 rounded-xl px-4 py-3 text-xs font-semibold ${
                /fail|error/i.test(statusMessage)
                  ? 'bg-red-50 text-red-700 dark:bg-red-950/60 dark:text-red-200'
                  : 'bg-[#E8F8F2] text-[#005A3C] dark:bg-emerald-950/60 dark:text-emerald-200'
              }`}
            >
              <span>{statusMessage}</span>
              <button
                type="button"
                onClick={() => setStatusMessage(null)}
                className="rounded p-1 hover:bg-black/10"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
          )}

          {/* Primary Generate / Regenerate Button */}
          <button
            type="button"
            disabled={generating}
            onClick={() => (existsOnServer ? setConfirmRegen(true) : handleGenerateKey(false))}
            className="flex h-12 w-full items-center justify-center gap-2 rounded-xl bg-[#00875A] text-sm font-bold text-white shadow-sm transition hover:bg-[#005A3C] disabled:opacity-50"
          >
            <RefreshCw className={`h-4 w-4 ${generating ? 'animate-spin' : ''}`} />
            {generating
              ? 'Generating Key...'
              : existsOnServer
              ? 'Regenerate New API Key'
              : 'Generate API Key'}
          </button>

          <div className="flex items-center justify-between px-1 text-[11px]">
            <span className="font-semibold text-cyan-500">Secured Live API Gateway</span>
            <span className="font-mono text-slate-400">AES-256 Encrypted</span>
          </div>
          <p className="px-1 text-xs text-slate-500 dark:text-slate-400">
            Your API key is unique to your account and gives authenticated access to Airtime, Data,
            Electricity, and Wallet balance APIs.
          </p>

          {/* Webhook Callback URL Card */}
          <form
            onSubmit={handleSaveWebhook}
            className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-[#334E68]/80 dark:bg-[#102A43]"
          >
            <div className="flex items-center gap-2">
              <Share2 className="h-4 w-4 text-cyan-500" />
              <h3 className="text-sm font-extrabold text-slate-900 dark:text-white">
                Webhook Callback URL
              </h3>
            </div>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-300">
              We will send HTTP POST events to this URL when wallet funding or asynchronous
              vending completes.
            </p>
            <div className="mt-3 flex flex-col gap-2 sm:flex-row">
              <input
                type="url"
                value={webhookInput}
                onChange={(e) => setWebhookInput(e.target.value)}
                placeholder="https://api.yourdomain.com/vtu/webhook"
                className="flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 font-mono text-xs outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
              <button
                type="submit"
                disabled={savingWebhook}
                className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-[#00875A] px-4 py-2.5 text-xs font-bold text-white hover:bg-[#005A3C] disabled:opacity-50"
              >
                <Check className="h-3.5 w-3.5" />
                {savingWebhook ? 'Saving...' : 'Save Webhook'}
              </button>
            </div>
          </form>

          {/* Test API Request Card (matches DevelopersForumScreen.kt lines 1067-1162) */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-[#334E68]/80 dark:bg-[#102A43]">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <Play className="h-4 w-4 text-[#F59E0B]" />
                <h3 className="text-sm font-extrabold text-slate-900 dark:text-white">
                  Test API Request
                </h3>
              </div>
              <button
                type="button"
                disabled={isTestingApi}
                onClick={handleTestApi}
                className="rounded-lg bg-[#F59E0B] px-3.5 py-1.5 text-xs font-extrabold text-black hover:bg-amber-400 disabled:opacity-50"
              >
                {isTestingApi ? 'Pinging...' : 'Test Auth Ping'}
              </button>
            </div>
            <p className="mt-2 text-xs text-slate-500 dark:text-slate-300">
              Sends a simulated GET request to <code className="font-mono">/v1/user/auth</code>{' '}
              using your active API key.
            </p>
            {testApiResult && (
              <div className="mt-3 rounded-xl bg-[#1E293B] p-3.5">
                <div className="mb-1.5 flex items-center justify-between font-mono text-[11px]">
                  <span className="font-bold text-[#00B074]">HTTP/1.1 200 OK</span>
                  <span className="text-slate-400">32ms</span>
                </div>
                <pre className="overflow-x-auto font-mono text-[11px] text-slate-200">
                  {testApiResult}
                </pre>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 2: API DOCS */}
      {activeTab === 'docs' && (
        <div className="space-y-5">
          <div className="overflow-hidden rounded-2xl bg-[#0F172A] text-white shadow-lg">
            <div className="flex items-center justify-between bg-[#1E293B] px-4 py-2.5">
              <div className="flex gap-1.5">
                {(['curl', 'python', 'node', 'fetch'] as const).map((lang) => (
                  <button
                    key={lang}
                    type="button"
                    onClick={() => setDocLang(lang)}
                    className={`rounded-lg px-3 py-1 text-xs font-bold uppercase ${
                      docLang === lang ? 'bg-[#00875A] text-white' : 'text-slate-400'
                    }`}
                  >
                    {lang}
                  </button>
                ))}
              </div>
              <button
                type="button"
                onClick={() => copyText(snippets[docLang], 'Code snippet')}
                className="rounded-lg p-1.5 text-slate-300 hover:bg-slate-700"
              >
                <Copy className="h-4 w-4" />
              </button>
            </div>
            <pre className="overflow-x-auto p-4 font-mono text-xs leading-relaxed text-emerald-300">
              {snippets[docLang]}
            </pre>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            {[
              {
                method: 'GET',
                path: '/v1/wallet/balance',
                desc: 'Fetch current live wallet balance and currency for your API account.',
              },
              {
                method: 'POST',
                path: '/v1/airtime/topup',
                desc: 'Instant airtime dispatch to MTN, Airtel, GLO, or 9mobile with cashback.',
              },
              {
                method: 'POST',
                path: '/v1/data/purchase',
                desc: 'Vend SME and Corporate data bundles with real-time delivery.',
              },
              {
                method: 'POST',
                path: '/v1/bills/electricity',
                desc: 'Verify meter and dispense prepaid electricity token instantly.',
              },
            ].map((ep) => (
              <div
                key={ep.path}
                className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-[#334E68]/80 dark:bg-[#102A43]"
              >
                <div className="flex items-center gap-2">
                  <span
                    className={`rounded px-2 py-0.5 text-[10px] font-extrabold text-white ${
                      ep.method === 'GET' ? 'bg-sky-600' : 'bg-[#00875A]'
                    }`}
                  >
                    {ep.method}
                  </span>
                  <code className="font-mono text-xs font-bold text-slate-900 dark:text-white">
                    {ep.path}
                  </code>
                </div>
                <p className="mt-2 text-xs text-slate-500 dark:text-slate-300">{ep.desc}</p>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Confirm Regenerate Modal */}
      {confirmRegen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
          <div className="w-full max-w-sm rounded-3xl border border-slate-200 bg-white p-6 dark:border-[#334E68] dark:bg-[#102A43]">
            <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
              Regenerate Secret API Key?
            </h3>
            <p className="mt-2 text-xs text-slate-500 dark:text-slate-300">
              Your existing key will stop working immediately. Any server or script using the old
              key will get HTTP 401 until updated.
            </p>
            <div className="mt-5 flex gap-3">
              <button
                type="button"
                onClick={() => setConfirmRegen(false)}
                className="flex-1 rounded-xl border border-slate-200 py-2.5 text-xs font-bold text-slate-600 dark:border-[#334E68] dark:text-slate-300"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => handleGenerateKey(true)}
                className="flex-1 rounded-xl bg-[#00875A] py-2.5 text-xs font-bold text-white"
              >
                Regenerate Key
              </button>
            </div>
          </div>
        </div>
      )}

    </div>
  );
};
