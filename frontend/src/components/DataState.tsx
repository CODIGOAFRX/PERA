import { LoaderCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from '../i18n/I18nProvider'
import { EmptyArt } from './Illustrations'

export function LoadingState({ label }: { label?: string }) {
  const { t } = useTranslation()
  return <div className="data-state" role="status" aria-live="polite" aria-busy="true"><LoaderCircle className="spin" size={22} aria-hidden="true" /><span>{label ?? t('common.loading')}</span></div>
}

export function EmptyState({ title, description, action }: { title: string; description: string; action?: ReactNode }) {
  return (
    <div className="empty-state">
      <EmptyArt />
      <h3>{title}</h3>
      <p>{description}</p>
      {action}
    </div>
  )
}
