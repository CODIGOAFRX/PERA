/**
 * Símbolo de PERA: la silueta de una pera (cuello estrecho, cuerpo ancho, rabito y hoja)
 * en blanco sobre una pastilla de tinta. En el tema oscuro se invierte.
 */
export function PearBrandMark({ className = '' }: { className?: string }) {
  return (
    <span className={`brand-mark ${className}`} aria-hidden="true">
      <svg viewBox="0 0 24 24" focusable="false">
        <rect className="brand-mark-tile" width="24" height="24" rx="6.5" />
        <g transform="translate(12 13.6) rotate(-10) scale(1.08) translate(-12 -13.6)">
          <path className="brand-mark-pear" d="M12 7.2C13.6 7.2 14.4 8.4 14.6 9.9C14.8 11.3 15.5 12.1 16.4 13.2C17.3 14.3 17.8 15.4 17.8 16.7C17.8 19.4 15.3 21 12 21C8.7 21 6.2 19.4 6.2 16.7C6.2 15.4 6.7 14.3 7.6 13.2C8.5 12.1 9.2 11.3 9.4 9.9C9.6 8.4 10.4 7.2 12 7.2Z" />
          <path className="brand-mark-stem" d="M12 7.4C12 6 12.4 4.8 13.2 3.9" />
          <path className="brand-mark-pear" d="M12.9 5.2C13.9 3.8 15.7 3.3 17.1 3.8C16.4 5.3 14.6 6 12.9 5.2Z" />
        </g>
      </svg>
    </span>
  )
}

/** Símbolo y nombre juntos, como se ven en la barra lateral y en la entrada. */
export function PearLogo({ className = '' }: { className?: string }) {
  return (
    <span className={`pera-logo ${className}`}>
      <PearBrandMark />
      <span className="pera-wordmark">pera</span>
    </span>
  )
}
