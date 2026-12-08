# 35 · Rediseño visual: marco, apartado general y tema oscuro

## Alcance

- **Marco:** barra lateral sin color sobre el fondo, contenido en una hoja blanca con filete. Cabecera de la hoja con la ruta (apartado / pantalla), el buscador general (Ctrl+K) y el botón de tema claro/oscuro.
- **Apartado general rediseñado:** Inicio, Impresión e informes, Agenda, Conexiones, Configuración, Usuarios y la entrada. El resto de pantallas hereda colores, letra y tema sin rediseñarse.
- **Logo:** una pera en blanco sobre una pastilla negra (se invierte en oscuro), también en el favicon.
- **Tema oscuro:** se cambia con un botón y se recuerda en el navegador (`pera.theme`). Por defecto, claro.
- Versión del programa **0.5**.

## Reglas

- **Colores:** todo sale de las variables de `frontend/src/styles/index.css` (`:root` y `:root[data-theme="dark"]`). Nada de colores fijos en pantallas nuevas.
- **Color de acción:** índigo pizarra (`--accent`), solo para la acción principal, los datos positivos y el foco. Lo activo, el logo, las ilustraciones y las gráficas van en tinta.
- **Letra:** Hanken Grotesk (400 a 600), alojada en el proyecto, con cifras tabulares.
- **Ilustraciones de línea** (`components/Illustrations.tsx`): 96 × 72, trazo de 1,5, dos rellenos neutros. Se usan en la entrada de cada apartado (`SectionIntro`), en estados vacíos y en la entrada.
- **Claridad:** cada apartado abre con qué es y para qué sirve; los formularios largos van en grupos con título; la ayuda larga se pliega; los informes se agrupan por área. No hay rótulos pequeños sobre los títulos.
- Ticket, etiquetas y QR impresos siguen en negro sobre blanco, con independencia del tema.
- Las variables `--pear-*` y `--canvas` quedan como alias de las nuevas para las pantallas antiguas; no se usan en código nuevo.

## Límites

- Caja (TPV), almacén y el resto de pantallas no se han rediseñado: solo heredan colores y letra. Arreglados aparte la gráfica de ventas por hora (enseña toda la jornada) y el botón Cobrar.
- La demo publicada no tiene grabadas algunas consultas del detalle de factura (correo, registro Veri*Factu, B2Brouter): ahí sale «Esta consulta no forma parte de la demo publicada». Para arreglarlo hay que volver a grabar la demo con el servidor local (`npm run record` en `infra/cloudflare-demo`).
- Sistema visual completo en [DESIGN.md](../DESIGN.md); contexto de producto en [PRODUCT.md](../PRODUCT.md).
