import type { ReactNode } from 'react'

/**
 * Entrada de un apartado: un dibujo, qué es esto y para qué sirve, y a la derecha
 * lo que convenga tener a mano (un estado, una acción). Ayuda a orientarse sin leer el formulario entero.
 */
export function SectionIntro({ art, title, description, aside, as: Heading = 'h2' }: { art: ReactNode; title: string; description: ReactNode; aside?: ReactNode; as?: 'h2' | 'h3' }) {
  return (
    <div className="section-intro">
      {art}
      <div className="section-intro-copy">
        <Heading>{title}</Heading>
        <p>{description}</p>
      </div>
      {aside && <div className="section-intro-aside">{aside}</div>}
    </div>
  )
}
