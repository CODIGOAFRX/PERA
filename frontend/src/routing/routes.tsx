import { BadgePercent, Banknote, BookOpenCheck, Boxes, CalendarDays, ChartColumnBig, MonitorSmartphone, ScanBarcode, Tags, MessageSquareWarning, Building2, Cable, FileCheck2, FileStack, FileText, History as HistoryIcon, LayoutDashboard, PackageSearch, Printer, ReceiptText, Settings, ShieldCheck, ShoppingCart, SlidersHorizontal, Truck, UserCog, Users, type LucideIcon } from 'lucide-react'
import { lazy, type ComponentType, type LazyExoticComponent } from 'react'
import type { UserRoleCode } from '../auth/AuthContext'
import type { TranslationKey } from '../i18n/catalogs'
import { matchPath } from './Router'

// Cada página se descarga al visitarla por primera vez: el paquete inicial solo lleva el armazón.
const ConnectionsPage = lazy(() => import('../pages/ConnectionsPage').then((module) => ({ default: module.ConnectionsPage })))
const AgendaPage = lazy(() => import('../pages/AgendaPage').then((module) => ({ default: module.AgendaPage })))
const ClaimsPage = lazy(() => import('../pages/ClaimsPage').then((module) => ({ default: module.ClaimsPage })))
const CommissionsPage = lazy(() => import('../pages/CommissionsPage').then((module) => ({ default: module.CommissionsPage })))
const BillingPage = lazy(() => import('../pages/BillingPage').then((module) => ({ default: module.BillingPage })))
const VerifactuPage = lazy(() => import('../pages/VerifactuPage').then((module) => ({ default: module.VerifactuPage })))
const CollectionsPage = lazy(() => import('../pages/CollectionsPage').then((module) => ({ default: module.CollectionsPage })))
const CatalogPage = lazy(() => import('../pages/CatalogPage').then((module) => ({ default: module.CatalogPage })))
const CatalogConfigurationPage = lazy(() => import('../pages/CatalogConfigurationPage').then((module) => ({ default: module.CatalogConfigurationPage })))
const CustomersPage = lazy(() => import('../pages/CustomersPage').then((module) => ({ default: module.CustomersPage })))
const DashboardPage = lazy(() => import('../pages/DashboardPage').then((module) => ({ default: module.DashboardPage })))
const FinancePage = lazy(() => import('../pages/FinancePage').then((module) => ({ default: module.FinancePage })))
const AccountingPage = lazy(() => import('../pages/AccountingPage').then((module) => ({ default: module.AccountingPage })))
const InventoryPage = lazy(() => import('../pages/InventoryPage').then((module) => ({ default: module.InventoryPage })))
const HistoryPage = lazy(() => import('../pages/HistoryPage').then((module) => ({ default: module.HistoryPage })))
const OperationsPage = lazy(() => import('../pages/OperationsPage').then((module) => ({ default: module.OperationsPage })))
const SalesPage = lazy(() => import('../pages/SalesPage').then((module) => ({ default: module.SalesPage })))
const SettingsPage = lazy(() => import('../pages/SettingsPage').then((module) => ({ default: module.SettingsPage })))
const PurchasesPage = lazy(() => import('../pages/PurchasesPage').then((module) => ({ default: module.PurchasesPage })))
const QuotesPage = lazy(() => import('../pages/QuotesPage').then((module) => ({ default: module.QuotesPage })))
const ReportsPage = lazy(() => import('../pages/ReportsPage').then((module) => ({ default: module.ReportsPage })))
const SuppliersPage = lazy(() => import('../pages/SuppliersPage').then((module) => ({ default: module.SuppliersPage })))
const UsersPage = lazy(() => import('../pages/UsersPage').then((module) => ({ default: module.UsersPage })))
const PosPage = lazy(() => import('../pages/PosPage').then((module) => ({ default: module.PosPage })))
const PosControlPage = lazy(() => import('../pages/PosControlPage').then((module) => ({ default: module.PosControlPage })))
const WarehouseScannerPage = lazy(() => import('../pages/WarehouseScannerPage').then((module) => ({ default: module.WarehouseScannerPage })))
const LabelsPage = lazy(() => import('../pages/LabelsPage').then((module) => ({ default: module.LabelsPage })))

export type NavigationGroup = 'general' | 'masterData' | 'operations'

export interface AppRoute {
  id: string
  path: string
  component: ComponentType | LazyExoticComponent<ComponentType>
  allowedRoles?: UserRoleCode[]
  /** Aplicación a pantalla completa, sin la barra lateral (TPV y almacén desde el móvil). */
  standalone?: boolean
  navigation: {
    labelKey: TranslationKey
    group: NavigationGroup
    groupLabelKey: TranslationKey
    icon: LucideIcon
  }
}

export const appRoutes: AppRoute[] = [
  { id: 'dashboard', path: '/', component: DashboardPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY', 'LOGISTICS', 'CATALOG'], navigation: { labelKey: 'nav.dashboard', group: 'general', groupLabelKey: 'nav.group.general', icon: LayoutDashboard } },
  { id: 'reports', path: '/impresion', component: ReportsPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY', 'LOGISTICS', 'CATALOG'], navigation: { labelKey: 'nav.printing', group: 'general', groupLabelKey: 'nav.group.general', icon: Printer } },
  { id: 'customers', path: '/clientes', component: CustomersPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.customers', group: 'masterData', groupLabelKey: 'nav.group.masterData', icon: Users } },
  { id: 'suppliers', path: '/proveedores', component: SuppliersPage, allowedRoles: ['OWNER', 'ADMIN', 'LOGISTICS'], navigation: { labelKey: 'nav.suppliers', group: 'masterData', groupLabelKey: 'nav.group.masterData', icon: Building2 } },
  { id: 'catalog', path: '/catalogo', component: CatalogPage, allowedRoles: ['OWNER', 'ADMIN', 'CATALOG'], navigation: { labelKey: 'nav.catalog', group: 'masterData', groupLabelKey: 'nav.group.masterData', icon: Boxes } },
  { id: 'catalogConfiguration', path: '/maestros', component: CatalogConfigurationPage, allowedRoles: ['OWNER', 'ADMIN', 'CATALOG'], navigation: { labelKey: 'nav.catalogConfiguration', group: 'masterData', groupLabelKey: 'nav.group.masterData', icon: SlidersHorizontal } },
  { id: 'quotes', path: '/presupuestos', component: QuotesPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.quotes', group: 'operations', groupLabelKey: 'nav.group.operations', icon: FileCheck2 } },
  { id: 'sales', path: '/ventas', component: SalesPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.sales', group: 'operations', groupLabelKey: 'nav.group.operations', icon: FileText } },
  { id: 'billing', path: '/facturacion', component: BillingPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.billing', group: 'operations', groupLabelKey: 'nav.group.operations', icon: FileStack } },
  { id: 'purchases', path: '/compras', component: PurchasesPage, allowedRoles: ['OWNER', 'ADMIN', 'LOGISTICS'], navigation: { labelKey: 'nav.purchases', group: 'operations', groupLabelKey: 'nav.group.operations', icon: ShoppingCart } },
  { id: 'pos', path: '/tpv', component: PosPage, standalone: true, allowedRoles: ['OWNER', 'ADMIN', 'CASHIER'], navigation: { labelKey: 'nav.pos', group: 'operations', groupLabelKey: 'nav.group.operations', icon: MonitorSmartphone } },
  { id: 'posControl', path: '/ventas-tpv', component: PosControlPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.posControl', group: 'operations', groupLabelKey: 'nav.group.operations', icon: ChartColumnBig } },
  { id: 'warehouseApp', path: '/almacen-movil', component: WarehouseScannerPage, standalone: true, allowedRoles: ['OWNER', 'ADMIN', 'LOGISTICS', 'WAREHOUSE'], navigation: { labelKey: 'nav.warehouseApp', group: 'operations', groupLabelKey: 'nav.group.operations', icon: ScanBarcode } },
  { id: 'labels', path: '/etiquetas', component: LabelsPage, allowedRoles: ['OWNER', 'ADMIN', 'LOGISTICS', 'CATALOG', 'WAREHOUSE'], navigation: { labelKey: 'nav.labels', group: 'operations', groupLabelKey: 'nav.group.operations', icon: Tags } },
  { id: 'inventory', path: '/almacen', component: InventoryPage, allowedRoles: ['OWNER', 'ADMIN', 'LOGISTICS'], navigation: { labelKey: 'nav.inventory', group: 'operations', groupLabelKey: 'nav.group.operations', icon: PackageSearch } },
  { id: 'finance', path: '/finanzas', component: FinancePage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.finance', group: 'operations', groupLabelKey: 'nav.group.operations', icon: ReceiptText } },
  { id: 'commissions', path: '/comisiones', component: CommissionsPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.commissions', group: 'operations', groupLabelKey: 'nav.group.operations', icon: BadgePercent } },
  { id: 'verifactu', path: '/verifactu', component: VerifactuPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.verifactu', group: 'operations', groupLabelKey: 'nav.group.operations', icon: ShieldCheck } },
  { id: 'collections', path: '/cartera', component: CollectionsPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.collections', group: 'operations', groupLabelKey: 'nav.group.operations', icon: Banknote } },
  { id: 'accounting', path: '/contabilidad', component: AccountingPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY'], navigation: { labelKey: 'nav.accounting', group: 'operations', groupLabelKey: 'nav.group.operations', icon: BookOpenCheck } },
  { id: 'operations', path: '/operaciones', component: OperationsPage, allowedRoles: ['OWNER', 'ADMIN', 'LOGISTICS'], navigation: { labelKey: 'nav.operations', group: 'operations', groupLabelKey: 'nav.group.operations', icon: Truck } },
  { id: 'claims', path: '/reclamaciones', component: ClaimsPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY', 'LOGISTICS'], navigation: { labelKey: 'nav.claims', group: 'operations', groupLabelKey: 'nav.group.operations', icon: MessageSquareWarning } },
  { id: 'agenda', path: '/agenda', component: AgendaPage, allowedRoles: ['OWNER', 'ADMIN', 'ECONOMY', 'LOGISTICS', 'CATALOG'], navigation: { labelKey: 'nav.agenda', group: 'general', groupLabelKey: 'nav.group.general', icon: CalendarDays } },
  { id: 'history', path: '/historial', component: HistoryPage, allowedRoles: ['OWNER', 'ADMIN'], navigation: { labelKey: 'nav.history', group: 'operations', groupLabelKey: 'nav.group.operations', icon: HistoryIcon } },
  { id: 'connections', path: '/conexiones', component: ConnectionsPage, allowedRoles: ['OWNER', 'ADMIN'], navigation: { labelKey: 'nav.connections', group: 'general', groupLabelKey: 'nav.group.general', icon: Cable } },
  { id: 'settings', path: '/configuracion', component: SettingsPage, allowedRoles: ['OWNER', 'ADMIN'], navigation: { labelKey: 'nav.settings', group: 'general', groupLabelKey: 'nav.group.general', icon: Settings } },
  { id: 'users', path: '/usuarios', component: UsersPage, allowedRoles: ['OWNER', 'ADMIN'], navigation: { labelKey: 'nav.users', group: 'general', groupLabelKey: 'nav.group.general', icon: UserCog } },
]

export function isRouteAllowed(route: AppRoute, roles: readonly UserRoleCode[]) {
  if (!route.allowedRoles) return true
  return route.allowedRoles.some((allowed) => roles.some((role) => role.toUpperCase() === allowed.toUpperCase()))
}

/**
 * Pantalla de entrada según el perfil. Quien solo es cajero entra al TPV y quien solo es operario
 * de almacén, a la aplicación del móvil; el resto, al resumen.
 */
export function homePathFor(roles: readonly UserRoleCode[]) {
  const upper = roles.map((role) => role.toUpperCase())
  if (upper.length > 0 && upper.every((role) => role === 'CASHIER')) return '/tpv'
  if (upper.length > 0 && upper.every((role) => role === 'WAREHOUSE')) return '/almacen-movil'
  return '/'
}

export function matchAppRoute(path: string) {
  for (const route of appRoutes) {
    const match = matchPath(route.path, path)
    if (match) return { route, params: match.params }
  }
  return null
}

export function isRouteActive(route: AppRoute, path: string) {
  return matchPath(route.path, path) !== null || (route.path !== '/' && path.startsWith(`${route.path}/`))
}
