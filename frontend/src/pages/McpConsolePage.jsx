import React, { useEffect, useState } from 'react';
import { CheckCircle2, KeyRound, Plug, RefreshCw, ShieldAlert, Terminal } from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';

export default function McpConsolePage() {
  const { triggerRefresh } = useApp();
  const [caps, setCaps] = useState(null);
  const [tokenInput, setTokenInput] = useState('');
  const [oauthUrl, setOauthUrl] = useState('');
  const [probeOutput, setProbeOutput] = useState('');
  const [error, setError] = useState('');

  const load = async () => {
    const res = await api.mcpCapabilities();
    setCaps(res);
  };

  useEffect(() => {
    load();
  }, []);

  const handleStartOAuth = async () => {
    setError('');
    const res = await api.mcpStartOAuth(`${window.location.origin.replace('5173', '8080')}/api/mcp/oauth/callback`);
    if (res.started && res.authorizeUrl) {
      setOauthUrl(res.authorizeUrl);
    } else {
      setError(res.error || 'Could not start OAuth flow');
    }
  };

  const handleSaveToken = async (e) => {
    e.preventDefault();
    setError('');
    try {
      await api.mcpSetToken(tokenInput);
      setTokenInput('');
      await load();
      triggerRefresh();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleDisconnect = async () => {
    await api.mcpDisconnect();
    await load();
    triggerRefresh();
  };

  const handleListTools = async () => {
    setError('');
    try {
      const res = await api.mcpToolsList();
      setProbeOutput(JSON.stringify(res, null, 2));
    } catch (err) {
      setError(err.message);
    }
  };

  if (!caps) return <div className="mx-auto max-w-6xl px-4 py-12 text-center text-sm text-slate-500">Loading MCP status...</div>;

  return (
    <div className="mx-auto max-w-6xl px-4 py-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-extrabold text-slate-900">
            Swiggy MCP Integration & Capability Boundary
          </h1>
          <p className="text-sm text-slate-500">
            Endpoint: <code className="bg-slate-100 px-1.5 py-0.5 rounded">{caps.endpoint}</code> • {caps.protocol}
          </p>
        </div>
        <span className={`rounded-full px-3.5 py-1 text-xs font-bold ${
          caps.oauthStatus?.connected ? 'bg-emerald-100 text-emerald-800' : 'bg-amber-100 text-amber-800'
        }`}>
          {caps.oauthStatus?.modeLabel}
        </span>
      </div>

      {/* OAuth 2.1 + PKCE Connection Panel */}
      <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
        <h2 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
          <Plug className="h-4 w-4 text-[#FC8019]" /> Connect Live Swiggy Food MCP (OAuth 2.1 PKCE)
        </h2>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={handleStartOAuth}
            className="inline-flex items-center gap-1.5 rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white cursor-pointer"
          >
            <KeyRound className="h-3.5 w-3.5" /> Start OAuth 2.1 PKCE Flow
          </button>
          <button
            onClick={handleListTools}
            className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 px-4 py-2 text-xs font-bold text-white cursor-pointer"
          >
            <Terminal className="h-3.5 w-3.5" /> Probe tools/list
          </button>
          {caps.oauthStatus?.connected && (
            <button onClick={handleDisconnect} className="rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-xs font-bold text-red-700 cursor-pointer">
              Disconnect Token
            </button>
          )}
        </div>

        {oauthUrl && (
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs space-y-1">
            <div className="font-bold text-emerald-900">Swiggy OAuth Authorization URL Ready:</div>
            <a href={oauthUrl} target="_blank" rel="noreferrer" className="text-emerald-700 underline break-all">
              {oauthUrl}
            </a>
          </div>
        )}

        <form onSubmit={handleSaveToken} className="flex gap-2">
          <input
            id="mcp-bearer-token"
            name="mcpBearerToken"
            value={tokenInput}
            onChange={(e) => setTokenInput(e.target.value)}
            placeholder="Or paste an existing Swiggy MCP Bearer JWT token..."
            className="flex-1 rounded-xl border border-slate-200 px-3 py-2 text-xs"
          />
          <button type="submit" className="rounded-xl border border-slate-300 bg-slate-100 px-4 py-2 text-xs font-bold text-slate-800 cursor-pointer">
            Bind Token
          </button>
        </form>

        {error && (
          <div className="rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">{error}</div>
        )}

        {probeOutput && (
          <pre className="max-h-60 overflow-auto rounded-xl bg-slate-900 p-3 text-[11px] text-emerald-300">
            {probeOutput}
          </pre>
        )}
      </div>

      {/* Real vs Simulated Matrix */}
      <div className="grid gap-6 md:grid-cols-2">
        <div className="rounded-2xl border border-emerald-200 bg-white p-5 space-y-3">
          <h3 className="font-display text-base font-bold text-emerald-900 flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 text-emerald-600" /> Supported by Swiggy Food MCP (Real)
          </h3>
          <div className="space-y-2.5">
            {caps.supportedBySwiggyMcp?.map((c) => (
              <div key={c.capability} className="rounded-xl border border-emerald-100 bg-emerald-50/40 p-3 text-xs">
                <div className="font-bold text-slate-900">{c.capability}</div>
                <div className="text-slate-600 mt-0.5">{c.notes}</div>
              </div>
            ))}
          </div>
        </div>

        <div className="rounded-2xl border border-amber-200 bg-white p-5 space-y-3">
          <h3 className="font-display text-base font-bold text-amber-900 flex items-center gap-2">
            <ShieldAlert className="h-4 w-4 text-amber-600" /> Simulated by Gate Windows Prototype
          </h3>
          <div className="space-y-2.5">
            {caps.simulatedByGateWindows?.map((c) => (
              <div key={c.capability} className="rounded-xl border border-amber-100 bg-amber-50/40 p-3 text-xs">
                <div className="font-bold text-slate-900">{c.capability}</div>
                <div className="text-slate-600 mt-0.5">{c.notes}</div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
