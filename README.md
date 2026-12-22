# PERA ERP

PERA es un ERP horizontal para pequeñas y medianas empresas. Usa Java 21 y Spring Boot en el backend, React + TypeScript en el frontend, PostgreSQL como base de datos y servicios con límites de dominio explícitos.

## Estado del proyecto

PERA es un monorepo de microservicios de granularidad gruesa. La plataforma actual incluye:

- `api-gateway`: entrada única, CORS, JWT, auditoría de mutaciones, enrutamiento y control de licencia.
- `identity-service`: empresas, usuarios, permisos, parámetros de empresa y almacenamiento seguro de logos.
- `master-data-service`: clientes, proveedores, productos, importación CSV/Excel, jerarquías, impuestos, tarifas, reglas de precio y embalajes.
- `sales-service`: numeraciones configurables, presupuestos, pedidos, albaranes, facturas, snapshots y conversiones.
- `finance-service`: formas de pago, vencimientos, recibos de cobro, remesas y caja, monedas, tipos de cambio, conversiones reproducibles y contabilidad inicial con plan de cuentas, bandeja de facturas y libro diario.
- Las remesas registran manualmente su presentación; no transmiten nada al banco. Sus cambios tienen auditoría transaccional con publicación duradera y reintentos; véase [alcance y límites](docs/27-remesas-auditoria-y-revision.md).
- `operations-service`: workflows configurables, transportistas, vehículos, rutas, fletes, expediciones y archivos enviados; compras (pedido, albarán de entrada y factura de proveedor), inventario por almacén con diario de movimientos, reclamaciones de clientes y agenda con listín de contactos.
- `activity-service`: historial central, exportación CSV y alertas personalizadas.
- `licensing-service`: emisión, activación, validación periódica, suspensión y revocación de licencias.
- React con dashboard económico comparativo, contabilidad visual, importadores de maestros, centro de informes imprimibles, rutas protegidas por perfil, administración de usuarios, barra lateral ajustable, selector persistente ES/EN y formatos por idioma/moneda.
- PostgreSQL 17 con una base lógica por servicio propietario, Flyway, seguridad por permisos, Actuator y OpenAPI.

La ampliación se controla con la matriz verificable de [`docs/11-ampliacion-plataforma.md`](docs/11-ampliacion-plataforma.md). PERA sigue siendo un producto en desarrollo: no debe presentarse todavía como un ERP contable/fiscal listo para producción.

## Arranque rápido

### Docker Compose

**Actualizaciones y pruebas de carga** — Lee primero la [guía de laboratorio y migración](docs/37-pruebas-docker-y-carga.md). El proyecto Docker habitual puede contener datos existentes.

Requiere Docker Compose y secretos propios. En una instalación nueva genera `infra/.env` con PowerShell o rellena los valores vacíos de la plantilla con secretos independientes. Para actualizar una instalación conserva sus claves y consulta la [guía de seguridad](docs/36-seguridad-despliegue.md).

```powershell
./scripts/init-deployment.ps1
docker compose --env-file infra/.env -f infra/docker-compose.yml up --build
```

Para servidores de clientes usa también `infra/compose.client.yml` y la guía de seguridad. El Compose básico escucha en `http://127.0.0.1:5173` y exige configurar el doble factor al entrar. En desarrollo local puedes activarlo desde **Seguridad y dispositivos**. En Docker nuevo se crea solo el propietario `admin`. Su contraseña inicial está en `PERA_BOOTSTRAP_ADMIN_PASSWORD`. Cámbiala tras el primer acceso. Los demás perfiles de ejemplo de esta tabla se crean con el script local de desarrollo.

| Usuario | Perfil | Acceso principal |
|---|---|---|
| `admin` | Propietario | Todo, incluida la protección del perfil propietario |
| `administracion` | Administrador | Todo y gestión de usuarios no propietarios |
| `economia` | Economía | Clientes, presupuestos, ventas, finanzas, cartera y caja |
| `logistica` | Logística | Proveedores, compras, almacén, logística y procesos |
| `catalogo` | Catálogo | Productos, precios, impuestos y embalajes |
| `cajero1`, `cajero2` | Caja (TPV) | Solo el TPV: entran directamente a elegir caja |
| `almacen1`, `almacen2` | Almacén (operario) | Solo la aplicación de almacén del móvil y etiquetas |

Artículos de tienda, existencias y ventas del día para probar el TPV y el almacén: `node scripts/seed-demo-tpv-almacen.mjs` con el entorno arrancado ([doc 28](docs/28-tpv-almacen-movil-etiquetas-listados.md)).

### Windows sin Docker

Requisitos: JDK 21, Maven 3.9+, Node.js 20+ y PostgreSQL 17+.

```powershell
.\scripts\start-local.ps1
```

Este script crea un clúster PostgreSQL aislado en `.runtime`, conserva sus datos entre arranques y levanta la aplicación completa. Para detenerla:

```powershell
.\scripts\stop-local.ps1
```

Para verificar cada parte manualmente:

```powershell
mvn -f backend/pom.xml clean verify
cd frontend
npm test
npm run build
```

## Correo comercial y conexiones

En `/conexiones`, un propietario o administrador configura SMTP y activa el envío automático de facturas. Presupuestos y facturas permiten enviar su PDF desde el detalle. Clientes, proveedores y transportistas incluyen dirección e IBAN opcionales. Consulta [configuración, seguridad y límites](docs/12-conexiones-correo.md).

## Licencias de instalación

El control permanece desactivado en desarrollo (`PERA_LICENSE_ENFORCEMENT_ENABLED=false`). Para activar una licencia emitida sin exponer el código en la línea de comandos:

```powershell
.\scripts\activate-license.ps1
```

El script devuelve las cuatro variables que deben guardarse en un gestor de secretos y configurarse en el gateway. Si se activa el control sin credenciales válidas, el gateway falla de forma cerrada.

## Validación

La verificación de cierre ejecuta el reactor Maven completo, las pruebas Vitest, el build de Vite, validación de Docker Compose, migraciones sobre PostgreSQL real y un recorrido HTTP a través del gateway. La regla de cierre, los comandos y las limitaciones actuales están en [`docs/11-ampliacion-plataforma.md`](docs/11-ampliacion-plataforma.md).

## Documentación

La visión, requisitos, arquitectura, modelo de datos, API y decisiones están en [`docs/`](docs/README.md). El documento funcional recibido se conserva en `docs/reference/` como fuente de contexto, no como contrato definitivo.

La [auditoría de generalización](docs/08-generalizacion-erp-horizontal.md) documenta el cambio a producto horizontal. No se ha borrado ningún modelo heredado: las piezas no transversales se conservan como compatibilidad congelada y quedan fuera de nuevos flujos.

## Principios

- Aislamiento multiempresa en cada agregado mediante `company_id` obtenido del JWT.
- Propiedad de datos por servicio; no hay joins entre bases de datos de servicios.
- Importes con `BigDecimal` y snapshots comerciales en documentos emitidos.
- Migraciones versionadas; Hibernate valida el esquema y no lo crea en producción.
- El núcleo no depende de modelos de un sector concreto; cualquier vertical futuro se integrará como extensión explícita.
- La contabilidad inicial exige asientos equilibrados e integra facturas de venta. Compras, conciliación, cierres y obligaciones fiscales siguen fuera del alcance operativo actual.
