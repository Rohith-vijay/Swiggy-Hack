import React, { useEffect, useRef, useState } from 'react';
import { MessageSquare, Send, Users } from 'lucide-react';

const AVATAR_COLORS = {
  Rohith: 'bg-sky-600',
  Mobina: 'bg-violet-600',
  Sneha: 'bg-emerald-600',
  Meghana: 'bg-rose-600',
  'Sai Teja': 'bg-amber-600',
  Pooja: 'bg-teal-600',
  Ananya: 'bg-pink-600',
  Karthik: 'bg-indigo-600',
  Priya: 'bg-fuchsia-600',
  Vikram: 'bg-cyan-600',
  Harsha: 'bg-lime-600',
  Niharika: 'bg-purple-600',
};

const QUICK_CHIPS = [
  'What is everyone ordering?',
  'Anyone ordering biryani?',
  '/status',
  'See you at the gate!',
];

function formatMessageTime(createdAt) {
  if (!createdAt) return '';
  try {
    return new Date(createdAt).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  } catch {
    return '';
  }
}

export default function WindowChatPanel({
  windowData,
  messages = [],
  activeStudent,
  onSend,
  busy = false,
  compact = false,
}) {
  const [text, setText] = useState('');
  const feedRef = useRef(null);

  useEffect(() => {
    if (feedRef.current) {
      feedRef.current.scrollTop = feedRef.current.scrollHeight;
    }
  }, [messages.length, windowData?.id]);

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!text.trim() || busy) return;
    onSend(text.trim());
    setText('');
  };

  return (
    <section
      aria-label="Window Group Chat"
      className={`flex h-[560px] ${compact ? '' : 'lg:h-[650px] lg:sticky lg:top-20'} flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm`}
    >
      {/* Header */}
      <div className="bg-slate-900 px-4 py-3 text-white space-y-1">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-[#FC8019] text-white">
              <MessageSquare className="h-4 w-4" />
            </span>
            <div className="min-w-0">
              <h3 className="font-display text-sm font-bold truncate">
                {windowData?.gateName || 'Gate Window'} Chat
              </h3>
              <p className="text-[11px] text-slate-300 truncate">
                {windowData?.windowLabel} • Separate window group
              </p>
            </div>
          </div>
          <span className="inline-flex items-center gap-1 rounded-full bg-white/10 px-2.5 py-0.5 text-[11px] font-semibold text-orange-200 shrink-0">
            <Users className="h-3 w-3" /> {windowData?.participantCount || 0}
          </span>
        </div>
        <div className="flex items-center justify-between text-[10px] text-slate-400 pt-0.5">
          <span>Chatting as <strong className="text-white">{activeStudent?.name}</strong></span>
          <span>{windowData?.currentItemCount || 0}/{windowData?.maxItemCapacity || 15} items</span>
        </div>
      </div>

      {/* Messages Feed */}
      <div ref={feedRef} className="flex-1 space-y-2.5 overflow-y-auto bg-slate-50 p-3" aria-live="polite">
        {messages.length === 0 ? (
          <div className="py-10 text-center text-xs text-slate-400">
            No messages yet in this window. Say hi to your gate peers!
          </div>
        ) : (
          messages.map((m) => {
            if (m.role === 'SYSTEM') {
              return (
                <p
                  key={m.id}
                  className="mx-auto max-w-[90%] rounded-full bg-slate-200/80 px-3 py-1 text-center text-[11px] font-medium text-slate-600"
                >
                  {m.messageText}
                </p>
              );
            }

            const isStudent = m.role === 'STUDENT';
            const isMine = isStudent && m.senderName === activeStudent?.name;
            const avatarColor = isStudent ? AVATAR_COLORS[m.senderName] || 'bg-slate-600' : 'bg-[#FC8019]';

            return (
              <div key={m.id} className={`flex items-end gap-2 ${isMine ? 'justify-end' : 'justify-start'}`}>
                {!isMine && (
                  <span
                    aria-hidden="true"
                    className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-[11px] font-bold text-white ${avatarColor}`}
                  >
                    {isStudent ? m.senderName?.charAt(0) : 'HB'}
                  </span>
                )}
                <div
                  className={`max-w-[82%] whitespace-pre-line rounded-2xl px-3.5 py-2 text-xs leading-relaxed ${
                    isMine
                      ? 'rounded-br-md bg-[#FC8019] text-white shadow-xs'
                      : isStudent
                        ? 'rounded-bl-md border border-slate-200 bg-white text-slate-800 shadow-xs'
                        : 'rounded-bl-md border border-orange-200 bg-orange-50 text-slate-800'
                  }`}
                >
                  {!isMine && (
                    <div className="text-[10px] font-bold text-slate-500 mb-0.5">{m.senderName}</div>
                  )}
                  <div>{m.messageText}</div>
                  {m.badgeText && (
                    <div className="mt-1 inline-block rounded-full bg-emerald-100 px-2 py-0.5 text-[10px] font-semibold text-emerald-800">
                      {m.badgeText}
                    </div>
                  )}
                  <div className={`mt-0.5 text-right text-[10px] ${isMine ? 'text-orange-100' : 'text-slate-400'}`}>
                    {formatMessageTime(m.createdAt)}
                  </div>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* Quick Chips & Input */}
      <div className="space-y-2 border-t border-slate-200 bg-white p-3">
        <div className="flex flex-wrap gap-1.5">
          {QUICK_CHIPS.map((chip) => (
            <button
              key={chip}
              type="button"
              disabled={busy}
              onClick={() => onSend(chip)}
              className="rounded-full border border-slate-200 bg-slate-50 px-2.5 py-1 text-[11px] font-semibold text-slate-700 hover:border-[#FC8019] hover:text-[#FC8019] transition cursor-pointer disabled:opacity-50"
            >
              {chip}
            </button>
          ))}
        </div>
        <form onSubmit={handleSubmit} className="flex gap-2">
          <input
            value={text}
            onChange={(e) => setText(e.target.value)}
            aria-label="Send message to window group chat"
            placeholder={`Message ${windowData?.gateName || 'group'}...`}
            className="flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs focus:border-[#FC8019] focus:bg-white focus:outline-none"
          />
          <button
            type="submit"
            disabled={busy || !text.trim()}
            className="inline-flex items-center gap-1 rounded-xl bg-[#FC8019] px-3.5 py-2 text-xs font-bold text-white hover:bg-orange-600 transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
          >
            <Send className="h-3.5 w-3.5" /> Send
          </button>
        </form>
      </div>
    </section>
  );
}
