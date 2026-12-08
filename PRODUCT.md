# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

Personal de oficina de pymes: administración, contabilidad, economía, logística y catálogo. Pasan muchas horas al día en PERA, con tablas, fichas y formularios, y repiten las mismas tareas (presupuestar, facturar, cobrar, comprar, mover existencias). Perfiles con su propia aplicación: cajeros (`/tpv`) y operarios de almacén con el móvil (`/almacen-movil`).

## Product Purpose

PERA es un ERP web para pymes. Su núcleo es horizontal, para cualquier pyme, y lo propio de un sector va como extensión opcional (vidrio, la primera). Éxito: que una pyme lleve su día a día entero en PERA (ventas, compras, almacén, cartera, contabilidad, Veri*Factu) sin necesitar otro programa.

## Positioning

Reglas y cálculos comprobados con datos de empresas reales, en una aplicación web moderna. Veri*Factu y factura electrónica propios, con el certificado de cada empresa.

## Operating Context

- Navegador de escritorio en la oficina, jornada completa; móvil para el almacén y pantalla de caja para el TPV.
- Buscador general con Ctrl+K; barra lateral agrupada en General, Datos maestros y Operaciones; acceso por perfil (OWNER, ADMIN, ECONOMY, LOGISTICS, CATALOG, CASHIER, WAREHOUSE).
- Documentos impresos: facturas, presupuestos, albaranes, pedidos, tickets de 80 mm y etiquetas.
- Demo pública de solo lectura en `pedrogomez.dev/proyecto/pera-erp/app/` (empresa `VISITA`, datos inventados).

## Capabilities and Constraints

- Frontend: React 19 + TypeScript + Vite, CSS propio (`frontend/src/styles/index.css` y `apps.css`), iconos `lucide-react`, sin librería de componentes.
- Interfaz en español de España; hay selector de idioma (i18n).
- Versión del programa en `frontend/package.json`, visible abajo del menú y en los avisos de error.
- Cambios mínimos y siguiendo el estilo del código de alrededor (ver `CLAUDE.md`).

## Brand Commitments

- Nombre: **PERA** (PERA ERP). El símbolo actual (una pera de trazo) no es un compromiso: el usuario lo considera feo y el logo está abierto del todo; solo se conserva el nombre.
- Restricciones visuales que fijó el usuario: minimalista, en la línea de sus otras aplicaciones; blanco por defecto con un botón para pasar a oscuro; colores planos; el verde se mantiene, pero más suave que el actual.
- El aspecto actual (lo hizo ChatGPT) se considera «AI slop»: es referencia de lo que no se quiere.

## Evidence on Hand

- Datos de demostración: `scripts/seed-demo-portfolio.mjs` (distribuidora con cinco meses de actividad) y `scripts/seed-demo-tpv-almacen.mjs`.
- Documentación de cada bloque en `docs/`.
- No hay clientes reales, testimonios ni cifras publicables: no inventarlos.

## Product Principles

1. Lo que ya funciona se respeta: se moderniza la forma, no se pierde comportamiento.
2. Densidad útil antes que decoración: quien trabaja ocho horas necesita ver y escanear mucha información sin cansarse.
3. Sin detalles técnicos a la vista: el usuario elige opciones con nombres claros, no patrones ni códigos.
4. Núcleo horizontal: nada del núcleo da por hecho un sector concreto.

## Accessibility & Inclusion

Foco visible con contraste mínimo de 3:1 y enlace para saltar al contenido (ya implementados). Uso prolongado: los dos temas, claro y oscuro, deben cumplir WCAG AA en texto.
