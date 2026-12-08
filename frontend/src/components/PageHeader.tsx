import type { LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'

interface PageHeaderProps {
  eyebrow?: string
  title: string
  description: string
  icon?: LucideIcon
  actions?: ReactNode
}

// El rótulo (eyebrow) y el icono ya no se pintan: la cabecera de la hoja dice en qué apartado estás
// y la barra lateral lleva el icono. Se aceptan para no tocar cada pantalla que los pasa.
export function PageHeader({ title, description, actions }: PageHeaderProps) {
  return (
    <header className="page-header">
      <div className="page-title-wrap">
        <div>
          <h1>{title}</h1>
          <p>{description}</p>
        </div>
      </div>
      {actions && <div className="page-actions">{actions}</div>}
    </header>
  )
}
