import type { ReactNode } from 'react'

/*
 * Ilustraciones de línea de PERA. Todas comparten caja (96 × 72), trazo de 1,5, esquinas
 * redondeadas, una línea de suelo y solo dos rellenos neutros: así se leen como una familia
 * y cambian solas con el tema claro u oscuro. Son decorativas: el texto de al lado explica.
 */
function Art({ children, className = '' }: { children: ReactNode; className?: string }) {
  return <svg className={`line-art ${className}`} viewBox="0 0 96 72" aria-hidden="true" focusable="false">{children}</svg>
}

const Ground = () => <path className="art-ground" d="M12 66h72" />

export function CompanyArt() {
  return <Art><Ground />
    <rect className="f2" x="60" y="34" width="17" height="32" rx="2" />
    <path d="M64 41h9M64 48h9M64 55h9" />
    <rect className="f1" x="24" y="18" width="36" height="48" rx="2" />
    <path d="M31 26h7v6h-7zM46 26h7v6h-7zM31 38h7v6h-7zM46 38h7v6h-7z" />
    <path d="M37 66V53h10v13" />
    <path d="M42 18V8" /><path className="f2" d="M42 8h10l-2.5 3.5L52 15H42" />
  </Art>
}

export function SeriesArt() {
  return <Art><Ground />
    <rect className="f2" x="40" y="8" width="34" height="44" rx="3" />
    <rect className="f2" x="33" y="13" width="34" height="46" rx="3" />
    <rect className="f1" x="26" y="18" width="36" height="46" rx="3" />
    <path d="M33 28h14M33 35h22M33 42h18M33 49h12" />
    <rect className="f2" x="45" y="53" width="12" height="7" rx="3.5" />
  </Art>
}

export function VerifactuArt() {
  return <Art><Ground />
    <rect className="f1" x="22" y="10" width="38" height="54" rx="3" />
    <path d="M29 19h18M29 25h24M29 31h14" />
    <rect className="f2" x="29" y="40" width="16" height="16" rx="1.5" />
    <path d="M32 43h4v4h-4zM38 43h4v4h-4zM32 49h4v4h-4zM39 50h2v2h-2z" />
    <path className="f1" d="M66 28l11 4.5v9c0 7.5-4.8 12.5-11 15-6.2-2.5-11-7.5-11-15v-9z" />
    <path d="M61 42.5l3.3 3.3 6.4-6.6" />
  </Art>
}

export function CurrenciesArt() {
  return <Art><Ground />
    <circle className="f2" cx="58" cy="34" r="16" />
    <path d="M58 26v16M54.5 29.5h5.5a3 3 0 0 1 0 6h-4a3 3 0 0 0 0 6h6" />
    <circle className="f1" cx="40" cy="44" r="17" />
    <circle cx="40" cy="44" r="12" strokeDasharray="2 3" />
    <path d="M45 39.2a6.5 6.5 0 1 0 0 9.6M33 42.2h9M33 45.8h9" />
  </Art>
}

export function LicensesArt() {
  return <Art><Ground />
    <rect className="f1" x="16" y="22" width="48" height="34" rx="4" />
    <path d="M24 32h18M24 39h26M24 46h12" />
    <circle className="f2" cx="70" cy="34" r="8" />
    <circle cx="70" cy="34" r="2.5" />
    <path d="M64.5 39.5L52 52M56 48l3.5 3.5M59.5 44.5l2.5 2.5" />
  </Art>
}

export function MailArt() {
  return <Art><Ground />
    <path d="M8 34h9M5 42h12M9 50h8" />
    <rect className="f1" x="30" y="10" width="38" height="30" rx="2" />
    <path d="M37 18h18M37 24h24" />
    <rect className="f1" x="22" y="28" width="54" height="36" rx="3" />
    <path d="M22 31l27 18 27-18" />
  </Art>
}

export function TaxOfficeArt() {
  return <Art><Ground />
    <path className="f2" d="M18 30L48 13l30 17z" />
    <rect className="f1" x="21" y="30" width="54" height="5" rx="1" />
    <path d="M28 35v22M40 35v22M56 35v22M68 35v22" />
    <rect className="f2" x="17" y="57" width="62" height="9" rx="1.5" />
    <circle cx="48" cy="24" r="2.5" />
  </Art>
}

export function PrintArt() {
  return <Art><Ground />
    <rect className="f1" x="30" y="10" width="36" height="22" rx="2" />
    <rect className="f2" x="16" y="28" width="64" height="26" rx="4" />
    <circle cx="71" cy="36" r="2" />
    <path d="M26 46h44" />
    <rect className="f1" x="30" y="46" width="36" height="20" rx="1.5" />
    <path d="M36 53h18M36 59h24" />
  </Art>
}

export function ReportsArt() {
  return <Art><Ground />
    <rect className="f1" x="22" y="8" width="52" height="56" rx="3" />
    <rect className="f2" x="30" y="28" width="6" height="10" rx="1" />
    <rect className="f2" x="40" y="20" width="6" height="18" rx="1" />
    <rect className="f2" x="50" y="30" width="6" height="8" rx="1" />
    <rect className="f2" x="60" y="16" width="6" height="22" rx="1" />
    <path d="M28 38h40M30 46h36M30 52h36M30 58h22" />
  </Art>
}

export function TeamArt() {
  return <Art><Ground />
    <circle className="f2" cx="60" cy="25" r="7.5" />
    <path className="f2" d="M45 56c0-8.5 6.7-15 15-15s15 6.5 15 15z" />
    <circle className="f1" cx="39" cy="30" r="8.5" />
    <path className="f1" d="M22 66c0-9.9 7.6-17.5 17-17.5S56 56.1 56 66z" />
  </Art>
}

export function CalendarArt() {
  return <Art><Ground />
    <rect className="f1" x="22" y="16" width="52" height="48" rx="4" />
    <path className="f2" d="M22 20a4 4 0 0 1 4-4h44a4 4 0 0 1 4 4v8H22z" />
    <path d="M34 11v10M62 11v10" />
    <path d="M31 38h4M41 38h4M51 38h4M61 38h4M31 48h4M41 48h4M61 48h4M31 56h4M41 56h4" />
    <rect className="f2" x="49" y="44" width="8" height="8" rx="2" />
  </Art>
}

export function EmptyArt() {
  return <Art><Ground />
    <path d="M48 10v7M37 14l3.5 5M59 14l-3.5 5" />
    <path className="f2" d="M26 34l-6-11h26l4 11zM70 34l6-11H50l-4 11z" />
    <rect className="f1" x="26" y="34" width="44" height="30" rx="2" />
    <path d="M40 44h16" />
  </Art>
}

/** Composición de la entrada: una factura delante y la gráfica del mes detrás. */
export function LoginArt() {
  return <svg className="line-art login-art" viewBox="0 0 240 150" aria-hidden="true" focusable="false">
    <path className="art-ground" d="M10 144h220" />
    <rect className="f2" x="104" y="14" width="112" height="78" rx="6" />
    <path d="M116 30h40" />
    <path d="M118 78l18-14 16 8 20-22 16 10 16-18" />
    <circle className="f1" cx="204" cy="42" r="3" />
    <rect className="f1" x="34" y="36" width="92" height="106" rx="5" />
    <path d="M48 52h30M48 60h46" />
    <path d="M48 78h64M48 88h64M48 98h64M48 108h40" />
    <path d="M86 126h26" />
    <rect className="f2" x="48" y="120" width="26" height="12" rx="6" />
  </svg>
}
