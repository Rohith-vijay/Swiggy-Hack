import React, { useEffect, useState, useCallback } from 'react';
import { CheckCircle2, KeyRound, Plug, RefreshCw, ShieldAlert, Terminal } from 'lucide-react';
import { api } from '../services/api';
import { useApp } from '../context/AppContext';

export default function McpConsolePage() {
  const { triggerRefresh } = useApp();
  const [caps, setCaps] = useState(null);
  const [tokenInput, setTokenInput] = useState('');
  const [oauthUrl, setOauthUrl] = useState('');
  const [probeOutput, setProbeOutput] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      setError('');
      const res = await api.mcpCapabilities();
      setCaps(res);
    } catch (err) {
      setError(err.message || 'Could not load Swiggy MCP status');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
    const onFocus = () => load();
    window.addEventListener('focus', onFocus);
    return () => window.removeEventListener('focus', onFocus);
  }, [load]);

  const handleStartOAuth = async () => {
    setError('');
    setBusy(true);
    try {
      const origin = window.location.port === '5173'
        ? `${window.location.protocol}//${window.location.hostname}:8080`
        : window.location.origin;
      const res = await api.mcpStartOAuth(`${origin}/api/mcp/oauth/callback`);
      if (res.started && res.authorizeUrl) {
        setOauthUrl(res.authorizeUrl);
      } else {
        setError(res.error || 'Could not start OAuth flow');
      }
    } catch (err) {
      setError(err.message || 'Could not initiate OAuth 2.1 flow');
    } finally {
      setBusy(false);
    }
  };

  const handleSaveToken = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await api.mcpSetToken(tokenInput);
      setTokenInput('');
      await load();
      triggerRefresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleDisconnect = async () => {
    setError('');
    setBusy(true);
    try {
      await api.mcpDisconnect();
      await load();
      triggerRefresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleListTools = async () => {
    setError('');
    setBusy(true);
    try {
      const res = await api.mcpToolsList();
      setProbeOutput(JSON.stringify(res, null, 2));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  if (loading) return <div className="mx-auto max-w-6xl px-4 py-12 text-center text-sm text-slate-500">Loading MCP status...</div>;

  return (
    <div className="mx-auto max-w-6xl px-4 py-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-extrabold text-slate-900">
            Swiggy MCP Integration & Capability Boundary
          </h1>
          <p className="text-sm text-slate-500">
            Endpoint: <code className="bg-slate-100 px-1.5 py-0.5 rounded">{caps?.endpoint || 'https://mcp.swiggy.com/food'}</code> • {caps?.protocol || 'Streamable HTTP'}
          </p>
        </div>
        <span className={`rounded-full px-3.5 py-1 text-xs font-bold ${
          caps?.oauthStatus?.connected ? 'bg-emerald-100 text-emerald-800' : 'bg-amber-100 text-amber-800'
        }`}>
          {caps?.oauthStatus?.modeLabel || 'UNAUTHENTICATED'}
        </span>
      </div>

      {/* OAuth 2.1 + PKCE Connection Panel */}
      <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
        <h2 className="font-display text-base font-bold text-slate-900 flex items-center gap-2">
          <Plug className="h-4 w-4 text-[#FC8019]" /> Connect Live Swiggy Food MCP (OAuth 2.1 PKCE)
        </h2>
        <div className="flex flex-wrap gap-2">
          <button
            disabled={busy}
            onClick={handleStartOAuth}
            className="inline-flex items-center gap-1.5 rounded-xl bg-[#FC8019] px-4 py-2 text-xs font-bold text-white disabled:opacity-50 cursor-pointer"
          >
            <KeyRound className="h-3.5 w-3.5" /> Start OAuth 2.1 PKCE Flow
          </button>
          <button
            disabled={busy}
            onClick={handleListTools}
            className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 px-4 py-2 text-xs font-bold text-white disabled:opacity-50 cursor-pointer"
          >
            <Terminal className="h-3.5 w-3.5" /> Probe Live <code className="rounded bg-slate-800 px-1 font-mono text-[11px]">tools/list</code>
          </button>
          <button
            disabled={busy}
            onClick={load}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-4 py-2 text-xs font-bold text-slate-700 cursor-pointer"
          >
            <RefreshCw className="h-3.5 w-3.5" /> Refresh Status
          </button>
          {caps?.oauthStatus?.connected && (
            <button
              disabled={busy}
              onClick={handleDisconnect}
              className="inline-flex items-center gap-1.5 rounded-xl border border-red-200 bg-red-50 px-4 py-2 text-xs font-bold text-red-700 cursor-pointer"
            >
              Disconnect Token
            </button>
          )}
        </div>

        {oauthUrl && (
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs space-y-1">
            <div className="font-bold text-emerald-900">Swiggy OAuth Authorization URL Ready:</div>
            <a href={oauthUrl} target="_blank" rel="noreferrer" className="text-blue-700 underline break-all">
              {oauthUrl}
            </a>
          </div>
        )}

        <form onSubmit={handleSaveToken} className="flex gap-2">
          <label htmlFor="mcp-bearer-token" className="sr-only">Swiggy MCP Bearer JWT Token</label>
          <input
            id="mcp-bearer-token"
            name="mcpBearerToken"
            value={tokenInput}
            onChange={(e) => setTokenInput(e.target.value)}
            placeholder="Or paste an existing Swiggy MCP Bearer JWT token..."
            className="flex-1 rounded-xl border border-slate-200 px-3 py-2 text-xs"
          />
          <button
            disabled={busy || !tokenInput.trim()}
            type="submit"
            className="rounded-xl border border-slate-300 bg-slate-100 px-4 py-2 text-xs font-bold hover:bg-slate-200 disabled:opacity-50 cursor-pointer"
          >
            Bind Token
          </button>
        </form>

        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 font-semibold">
            {error}
          </div>
        )}

        {probeOutput && (
          <pre className="rounded-xl bg-slate-900 p-4 text-[11px] text-emerald-300 overflow-x-auto max-h-64">
            {probeOutput}
          </pre>
        )}
      </div>

      {/* Capability Boundary Matrix */}
      {caps && (
        <div className="grid gap-6 md:grid-cols-2">
          <div className="rounded-2xl border border-emerald-200 bg-white p-5 space-y-3">
            <div className="flex items-center gap-2 font-display text-base font-bold text-emerald-900">
              <CheckCircle2 className="h-5 w-5 text-emerald-600" />
              <span>Real Supported Swiggy Food MCP Capabilities</span>
            </div>
            <p className="text-xs text-slate-500">
              Based on Swiggy’s published reference for {caps.endpoint} ({caps.auth}).
            </p>
            <div className="space-y-2 text-xs">
              {(caps.supportedBySwiggyMcp || caps.supportedLiveMcpTools || []).map((t) => {
                const title = t.capability || t.name;
                const desc = t.notes || t.purpose;
                return (
                  <div key={title} className="rounded-xl bg-emerald-50/70 border border-emerald-100 p-3">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono font-bold text-emerald-900">{title}</span>
                      {t.domain && (
                        <span className="rounded-md bg-emerald-100 px-1.5 py-0.5 text-[10px] font-bold uppercase text-emerald-800">
                          {t.domain}
                        </span>
                      )}
                    </div>
                    <div className="text-slate-600 mt-0.5">{desc}</div>
                  </div>
                );
              })}
            </div>
          </div>

          <div className="rounded-2xl border border-amber-200 bg-white p-5 space-y-3">
            <div className="flex items-center gap-2 font-display text-base font-bold text-amber-900">
              <ShieldAlert className="h-5 w-5 text-amber-600" />
              <span>Explicitly Simulated Prototype Capabilities</span>
            </div>
            <p className="text-xs text-slate-500">
              Not supported by public Swiggy MCP; implemented transparently in our coordination & optimization layer.
            </p>
            <div className="space-y-2 text-xs">
              {(caps.simulatedByGateWindows || caps.simulatedCapabilities || []).map((t) => {
                const title = t.capability || t.name;
                const desc = t.notes || t.reason;
                return (
                  <div key={title} className="rounded-xl bg-amber-50/70 border border-amber-100 p-3">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-bold text-amber-950">{title}</span>
                      {t.domain && (
                        <span className="rounded-md bg-amber-100 px-1.5 py-0.5 text-[10px] font-bold uppercase text-amber-900">
                          {t.domain}
                        </span>
                      )}
                    </div>
                    <div className="text-slate-700 mt-0.5">{desc}</div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
