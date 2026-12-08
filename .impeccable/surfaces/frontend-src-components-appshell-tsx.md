---
version: 1
slug: "frontend-src-components-appshell-tsx"
primary_target: "frontend/src/components/AppShell.tsx"
related_targets: ["frontend/src/pages/DashboardPage.tsx","frontend/src/pages/LoginPage.tsx","frontend/src/pages/ReportsPage.tsx","frontend/src/pages/AgendaPage.tsx","frontend/src/pages/ConnectionsPage.tsx","frontend/src/pages/SettingsPage.tsx","frontend/src/pages/UsersPage.tsx"]
---

# Marco y apartado general de PERA

Alcance: marco de la aplicación (barra lateral, cabecera, tema claro/oscuro, entrada) y el grupo General: Inicio, Impresión e informes, Agenda, Conexiones, Configuración y Usuarios. Las demás pantallas solo heredan tokens, tipografía y tema; no se rediseñan. Logo y favicon nuevos (solo se conserva el nombre PERA).

Modo: operate. Público: personal de oficina de pymes, jornada completa. Tarea en Inicio: ver cómo va el mes, qué toca hoy y abrir el documento con un clic.

## Direction contract

THESIS: PERA en una sola escala neutra: la interfaz se retira y quedan los datos. Rechaza el ERP de tarjetas con sombra, iconos en cuadritos de color y verde por todas partes.

OWN-WORLD: escala neutra de #fafafa a #0b0b0c y su espejo oscuro (#0c0c0d a #f2f2f2); filetes de 1px, radios 8 y 12px, sin sombras salvo menús flotantes. Hanken Grotesk a 400/500/600 con cifras tabulares. Un índigo pizarra plano (#4b4fd1; texto #4347c4; en oscuro #9ea1ff) con tres trabajos: acción principal, dato positivo y foco. Lo activo, el logo (pera en blanco y negro), las ilustraciones de línea y las gráficas van en tinta. Rojo y ámbar solo para estados.

STORY: quien entra entiende en un vistazo cómo va el mes frente al anterior, ve su agenda del día y los últimos documentos, y salta a cualquier pantalla con Ctrl+K.

FIRST VIEWPORT: barra lateral sin color sobre el fondo #fafafa; el contenido en una hoja blanca con filete y radio 12px; cabecera de la hoja con el nombre de la pantalla, buscador Ctrl+K y botón claro/oscuro. Inicio: saludo y fecha a la izquierda, «Nuevo documento» (índigo, único relleno de color) a la derecha; una fila de cuatro cifras dentro de un mismo marco con divisiones; debajo, la gráfica diaria (2/3) y la agenda de hoy (1/3); después la tabla de documentos recientes. Movimiento de firma: cada cifra lleva debajo su prueba, la línea fina de su evolución en el mes y el detalle que la explica.

FORM: catálogo, retador competitivo elegido por el usuario (digital-design-canon-monochrome-product-marketing); seed:2105ff7de0b8659e.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance

## Decisiones abiertas

- La tabla «pendiente de atender» del boceto necesita datos que el front no pide hoy (recibos vencidos, albaranes sin facturar); se queda para cuando haya un endpoint que lo resuma.
