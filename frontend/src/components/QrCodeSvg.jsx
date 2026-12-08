import React, { useEffect, useState } from 'react';
import QRCode from 'qrcode';

export default function QrCodeSvg({ value, size = 112 }) {
  const [svg, setSvg] = useState('');

  useEffect(() => {
    let cancelled = false;
    if (!value) {
      setSvg('');
      return;
    }
    QRCode.toString(value, { type: 'svg', margin: 1, width: size })
      .then((str) => {
        if (!cancelled) setSvg(str);
      })
      .catch(() => {
        if (!cancelled) setSvg('');
      });
    return () => {
      cancelled = true;
    };
  }, [value, size]);

  if (!svg) {
    return (
      <div
        style={{ width: size, height: size }}
        className="flex items-center justify-center rounded-lg border border-slate-200 bg-slate-50 text-[10px] text-slate-400"
      >
        QR
      </div>
    );
  }

  return (
    <div
      style={{ width: size, height: size }}
      className="rounded-lg border border-slate-200 bg-white p-1 shrink-0 [&>svg]:w-full [&>svg]:h-full"
      dangerouslySetInnerHTML={{ __html: svg }}
    />
  );
}
