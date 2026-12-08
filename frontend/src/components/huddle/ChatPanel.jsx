import React, { useEffect, useRef, useState } from 'react';
import { Play, Send } from 'lucide-react';
import { Button, rupees } from './ui';
import { nextScriptLine } from './demoScript';

const NAME_COLOURS = {
  Rohith: 'bg-sky-600',
  Mobina: 'bg-violet-600',
  Sneha: 'bg-emerald-600',
  Meghana: 'bg-rose-600',
  'Sai Teja': 'bg-amber-600',
  Pooja: 'bg-teal-600',
};

const QUICK_LINES = ["what's in the mess today?", 'anyone up for biryani at 9?', 'same for me', 'how much do I pay?'];

function timeOf(message) {
  return message.createdAt
    ? new Date(message.createdAt).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
    : '';
}

function Message({ message, persona }) {
  const student = message.role === 'STUDENT';
  const mine = student && message.senderName === persona.name;
  if (message.role === 'SYSTEM') {
    return (
      <p className="mx-auto max-w-[90%] rounded-lg bg-slate-200/70 px-3 py-1.5 text-center text-[11px] text-slate-600">
        {message.messageText}
      </p>
    );
  }
  return (
    <div className={`flex items-end gap-2 ${mine ? 'justify-end' : 'justify-start'}`}>
      {!mine && (
        <span
          aria-hidden="true"
          className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-[11px] font-bold text-white ${
            student ? NAME_COLOURS[message.senderName] || 'bg-slate-500' : 'bg-[#FC8019]'
          }`}
        >
          {student ? message.senderName.charAt(0) : 'HB'}
        </span>
      )}
      <div
        className={`max-w-[80%] whitespace-pre-line rounded-2xl px-3.5 py-2 text-[13px] leading-relaxed ${
          mine
            ? 'rounded-br-md bg-[#FC8019] text-white'
            : student
              ? 'rounded-bl-md bg-white text-slate-800 shadow-sm'
              : 'rounded-bl-md border border-orange-200 bg-orange-50 text-slate-800'
        }`}
      >
        {!mine && <div className="text-[11px] font-bold text-slate-500">{message.senderName}</div>}
        {message.messageText}
        {message.badgeText && <div className="mt-1 text-[11px] font-semibold text-emerald-700">{message.badgeText}</div>}
        <div className={`text-right text-[10px] ${mine ? 'text-orange-100' : 'text-slate-400'}`}>{timeOf(message)}</div>
      </div>
    </div>
  );
}

export default function ChatPanel({ messages, personas, persona, onPersona, onSend, onScriptLine, pending, onPick, busy }) {
  const [text, setText] = useState('');
  const feed = useRef(null);
  const next = nextScriptLine(messages);

  useEffect(() => {
    if (feed.current) feed.current.scrollTop = feed.current.scrollHeight;
  }, [messages.length]);

  const submit = (e) => {
    e.preventDefault();
    if (!text.trim() || busy) return;
    onSend(text.trim());
    setText('');
  };

  return (
    <section className="flex h-[680px] flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white lg:sticky lg:top-20">
      <div className="space-y-2 bg-slate-900 px-4 py-3 text-white">
        <div>
          <div className="font-display text-sm font-bold">Block A hostel group</div>
          <div className="text-[11px] text-slate-300">
            {personas.length} students and Huddle Bot · simulated chat, English phrases
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-1.5 text-xs" role="group" aria-label="Choose who is typing">
          <span className="text-slate-400">You are</span>
          {personas.map((p) => (
            <button
              key={p.id}
              type="button"
              aria-pressed={persona.id === p.id}
              onClick={() => onPersona(p)}
              className={`cursor-pointer rounded-lg px-2.5 py-1 font-semibold ${
                persona.id === p.id ? 'bg-[#FC8019] text-white' : 'bg-slate-800 text-slate-300 hover:bg-slate-700'
              }`}
            >
              {p.name}
            </button>
          ))}
        </div>
      </div>

      <div ref={feed} className="flex-1 space-y-2.5 overflow-y-auto bg-slate-100 p-3" aria-live="polite">
        {messages.map((m) => (
          <Message key={m.id} message={m} persona={persona} />
        ))}
      </div>

      {pending?.candidates?.length > 0 && (
        <div className="space-y-2 border-t border-amber-200 bg-amber-50 px-4 py-2.5">
          <div className="text-xs font-semibold text-amber-900">
            {pending.memberName}, which one? (qty {pending.quantity})
          </div>
          <div className="flex flex-wrap gap-1.5">
            {pending.candidates.map((c) => (
              <Button key={c.id} small disabled={busy} onClick={() => onPick(c)}>
                {c.name} · {rupees(c.priceInr)}
              </Button>
            ))}
          </div>
        </div>
      )}

      <div className="space-y-2 border-t border-slate-200 p-3">
        {next && (
          <button
            type="button"
            disabled={busy}
            onClick={() => onScriptLine(next)}
            className="flex w-full cursor-pointer items-center gap-2 rounded-xl border border-dashed border-[#FC8019] bg-orange-50 px-3 py-2 text-left text-xs text-slate-700 disabled:opacity-50"
          >
            <Play className="h-4 w-4 shrink-0 text-[#FC8019]" />
            <span>
              <span className="font-bold">
                Demo line {next.number} of {next.total}, {next.who}:
              </span>{' '}
              “{next.text}”
              {next.note && <span className="block text-[11px] text-slate-500">{next.note}</span>}
            </span>
          </button>
        )}
        <div className="flex flex-wrap gap-1.5">
          {QUICK_LINES.map((line) => (
            <Button key={line} small disabled={busy} onClick={() => onSend(line)}>
              {line}
            </Button>
          ))}
        </div>
        <form onSubmit={submit} className="flex gap-2">
          <input
            value={text}
            onChange={(e) => setText(e.target.value)}
            aria-label="Chat message"
            placeholder="Message the group…"
            className="flex-1 rounded-xl border border-slate-300 px-3 py-2 text-sm focus:border-[#FC8019] focus:outline-none"
          />
          <Button variant="primary" type="submit" disabled={busy || !text.trim()}>
            <Send className="h-4 w-4" /> Send
          </Button>
        </form>
      </div>
    </section>
  );
}
