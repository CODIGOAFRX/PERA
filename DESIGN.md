---
name: PERA ERP
description: ERP para pymes en una sola escala neutra; la interfaz se retira y quedan los datos.
colors:
  accent: "#4b4fd1"
  accent-hover: "#3e42b8"
  accent-text: "#4347c4"
  accent-mark: "#6b6fe0"
  accent-soft: "#efeffc"
  accent-line: "#d0d1f6"
  focus-ring: "#4b4fd1"
  bg: "#fafafa"
  surface: "#ffffff"
  surface-2: "#f5f5f5"
  surface-3: "#ececec"
  line: "#e8e8e8"
  line-strong: "#d4d4d4"
  ink: "#0b0b0c"
  ink-2: "#333336"
  muted: "#5f5f63"
  subtle: "#747478"
  on-strong: "#ffffff"
  chart-previous: "#b5b5b9"
  danger: "#b3372b"
  danger-soft: "#fcefed"
  danger-line: "#f1cdc8"
  warning: "#85590a"
  warning-soft: "#fbf4e4"
  warning-line: "#ecdbb0"
  info: "#346582"
  info-soft: "#eef4f8"
  info-line: "#cfdfea"
typography:
  display:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "clamp(34px, 4vw, 52px)"
    fontWeight: 600
    lineHeight: 1.04
    letterSpacing: "-0.04em"
  headline:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, sans-serif"
    fontSize: "clamp(22px, 2.1vw, 26px)"
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: "-0.028em"
  figure:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, sans-serif"
    fontSize: "clamp(22px, 1.9vw, 27px)"
    fontWeight: 600
    lineHeight: 1.15
    letterSpacing: "-0.03em"
    fontFeature: "tnum"
  section:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, sans-serif"
    fontSize: "15px"
    fontWeight: 600
    letterSpacing: "-0.01em"
  title:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, sans-serif"
    fontSize: "14.5px"
    fontWeight: 600
    letterSpacing: "-0.01em"
  body:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, sans-serif"
    fontSize: "13.5px"
    fontWeight: 400
    lineHeight: 1.4
    fontFeature: "tnum"
  label:
    fontFamily: "Hanken Grotesk, ui-sans-serif, system-ui, sans-serif"
    fontSize: "12.5px"
    fontWeight: 500
    lineHeight: 1.4
rounded:
  sm: "6px"
  md: "8px"
  lg: "12px"
  pill: "999px"
spacing:
  hairline: "1px"
  xs: "8px"
  sm: "10px"
  md: "16px"
  lg: "20px"
  xl: "24px"
  page-x: "32px"
components:
  button-primary:
    backgroundColor: "{colors.accent}"
    textColor: "{colors.on-strong}"
    typography: "{typography.label}"
    rounded: "{rounded.md}"
    padding: "7px 14px"
    height: "36px"
  button-primary-hover:
    backgroundColor: "{colors.accent-hover}"
  button-secondary:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "7px 14px"
    height: "36px"
  button-secondary-hover:
    backgroundColor: "{colors.surface-2}"
  button-danger:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.danger}"
    rounded: "{rounded.md}"
    padding: "7px 14px"
  icon-button:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.muted}"
    rounded: "{rounded.md}"
    size: "34px"
  input:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "8px 11px"
    height: "38px"
  nav-link:
    textColor: "{colors.ink-2}"
    typography: "{typography.body}"
    rounded: "7px"
    padding: "0 8px"
    height: "34px"
  nav-link-active:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.ink}"
  panel:
    backgroundColor: "{colors.surface}"
    rounded: "{rounded.lg}"
    padding: "16px 20px"
  section-intro:
    backgroundColor: "{colors.surface-2}"
    textColor: "{colors.ink}"
    rounded: "{rounded.lg}"
    padding: "14px 20px"
  line-art:
    textColor: "{colors.ink-2}"
    width: "96px"
    height: "72px"
  brand-mark:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.surface}"
    size: "26px"
  status-badge-success:
    backgroundColor: "{colors.accent-soft}"
    textColor: "{colors.accent-text}"
    rounded: "{rounded.sm}"
    padding: "2px 8px"
    height: "22px"
  status-badge-neutral:
    backgroundColor: "{colors.surface-2}"
    textColor: "{colors.ink-2}"
    rounded: "{rounded.sm}"
    padding: "2px 8px"
---

# Design System: PERA ERP

## Overview

**Creative North Star: "La hoja en blanco del contable"**

PERA vive en una sola escala neutra, de un gris casi blanco a un negro de tinta, y su espejo oscuro. La interfaz se retira para que queden los datos: barra lateral sin color sobre el fondo, el trabajo en una hoja blanca con filete de 1px y esquinas de 12px, cifras tabulares en Hanken Grotesk y un único índigo pizarra plano que solo aparece donde hace falta decidir o celebrar algo. La marca es blanco y negro: una pera en silueta sobre una pastilla de tinta. El mundo es el retador de catálogo *digital-design-canon-monochrome-product-marketing*, elegido por el usuario: la sobriedad de una web de producto monocroma trasladada a una herramienta que se usa ocho horas al día.

La densidad es de oficina: textos de 13–13,5px, filas de 50px, rótulos en gris medio y peso 500 para lo que manda. La profundidad se hace con filetes y tonos (fondo, hoja, superficie 2 y 3), no con sombras. Las gráficas son tinta sobre blanco: la serie actual en negro y la anterior en gris discontinuo. Rojo, ámbar y azul quedan para estados. Para orientar sin obligar a leer el formulario entero, cada apartado abre con una entrada que dice para qué sirve, acompañada de una ilustración de línea en los mismos neutros; los campos van agrupados con un título y la ayuda larga se pliega.

Se rechaza de forma explícita el ERP de tarjetas con sombra, iconos dentro de cuadritos de color y color de marca por todas partes (el aspecto anterior, que el usuario considera «AI slop»), y también el verde, que el usuario retiró de la marca.

**Key Characteristics:**
- Una escala neutra de once pasos y su espejo oscuro, conmutados con `data-theme="dark"` en `<html>`; claro por defecto.
- Índigo pizarra plano en tres sitios por pantalla como mucho: acción principal, dato positivo y foco.
- Logotipo en blanco y negro: silueta de pera blanca sobre pastilla de tinta, invertida en oscuro.
- Ilustraciones de línea de una sola familia (96 × 72, trazo 1,5, dos rellenos neutros y suelo) en la entrada de cada apartado, los estados vacíos y la entrada.
- Filetes de 1px y radios de 6, 8 y 12px; sin sombras salvo en lo que flota.
- Hanken Grotesk variable 400–600 autoalojada, cifras tabulares en todo el documento.
- Gráficas en tinta: actual en negro, anterior en gris discontinuo; nunca índigo.

## Colors

Una escala neutra fría casi sin croma, un índigo pizarra contenido como única voz de acción y tres colores de estado. No hay verde en ninguna parte de la marca.

### Primary
- **Índigo Pizarra** (`accent`): relleno del botón principal («Nuevo documento», «Entrar»), borde de campos con foco, casillas y cursor de texto, y la selección de texto al 22%. En oscuro pasa a #9ea1ff con texto `on-strong` casi negro encima. Su hover es **Índigo Hondo** (`accent-hover`; oscuro #b4b6ff).
- **Índigo Texto** (`accent-text`): cifras positivas (KPI, tendencias al alza, «Mes en buen ritmo») y texto de la insignia de éxito; más oscuro que el relleno para pasar AA sobre blanco. Oscuro #aaadff.
- **Índigo Anillo** (`focus-ring`): contorno de 2px de todo elemento con foco de teclado. En claro coincide con el relleno; en oscuro sube a #aaadff.
- **Índigo Velo** (`accent-soft`) e **Índigo Filete** (`accent-line`): fondo y filete de la insignia «hecho/cobrado», del resultado correcto de una importación y del cuadre de un asiento. Oscuro #1c1d3b y #35377c.
- **Índigo Claro** (`accent-mark`): ya no colorea el logotipo. Solo sobrevive a través del alias heredado `--pear-400`; no se usa en código nuevo.

### Neutral
- **Fondo de Oficina** (`bg`): lienzo de la aplicación, de la barra lateral y de la pantalla de entrada. Oscuro #0b0b0c.
- **Hoja** (`surface`): la hoja de contenido, paneles, campos, botones secundarios, el relleno claro de las ilustraciones y la pera del logotipo. Oscuro #131315.
- **Superficie 2 / 3** (`surface-2`, `surface-3`): hover de filas y botones y fondo de la entrada de apartado; pista de medidores, avatares y el relleno oscuro de las ilustraciones. Oscuro #1b1b1e y #242428.
- **Filete** (`line`) y **Filete Firme** (`line-strong`): divisiones de 1px; el firme para bordes de campos, botones secundarios y la línea de suelo de las ilustraciones. Oscuro #26262a y #37373c.
- **Tinta** (`ink`): títulos, cifras, serie actual de las gráficas, estado seleccionado (anillo de 1px), contadores de navegación y la pastilla del logotipo. Oscuro #f2f2f3.
- **Tinta 2** (`ink-2`): texto de celdas, enlaces de navegación y trazo de las ilustraciones. Oscuro #d4d4d7.
- **Gris Rótulo** (`muted`): descripciones, cabeceras de tabla, etiquetas de KPI, rótulos de grupo de informes, iconos. Oscuro #a4a4aa.
- **Gris Sutil** (`subtle`): marcadores de posición, versión, rótulos de grupo de navegación. Oscuro #8c8c92.
- **Gris Mes Anterior** (`chart-previous`): serie de comparación, siempre discontinua. Oscuro #55555c.

### Estados
- **Rojo Teja** (`danger`, `danger-soft`, `danger-line`): errores, cifras negativas, botón de borrar. Oscuro #f08a7e / #2c1613 / #5c2b25.
- **Ámbar Ocre** (`warning`, `warning-soft`, `warning-line`): pendientes y avisos. Oscuro #e2b55c / #2a2213 / #5a4720.
- **Azul Pizarra** (`info`, `info-soft`, `info-line`): estados informativos. Oscuro #8cbbd9 / #11202a / #2a4558.

### Named Rules
**The Scarce Indigo Rule.** El índigo aparece en tres papeles y nada más: la acción principal (único relleno de color de la vista), los datos positivos y el foco (anillo, borde de campo, casillas y cursor). Lo activo, lo seleccionado, el logotipo, las ilustraciones y las gráficas van en tinta.

**The Ink Chart Rule.** Las gráficas se dibujan en `ink` (actual) y `chart-previous` discontinuo (anterior). El color de acción o de estado nunca rellena una serie.

**The Monochrome Mark Rule.** El símbolo de PERA es blanco y negro y nada más: pastilla `ink` y pera `surface`, que se invierten solas en oscuro. El favicon fija la pastilla #0b0b0c y la pera blanca. Ningún color de acción entra en el logotipo.

**The Legacy Alias Rule.** Las variables `--pear-50` a `--pear-800` y `--canvas` son alias de la escala nueva (ahora apuntan al índigo) para que las pantallas fuera del rediseño sigan funcionando. No se usan en código nuevo.

**The Paper Stays Paper Rule.** Ticket de 80 mm, etiquetas y QR de Veri*Factu imprimen negro sobre blanco fijo, en ambos temas, a propósito: son papel y lectores de códigos.

## Typography

**Display Font:** Hanken Grotesk (con ui-sans-serif, system-ui, -apple-system, Segoe UI)
**Body Font:** Hanken Grotesk, la misma familia
**Label/Mono Font:** ninguna aparte; las cifras usan `tabular-nums` en `:root`

**Character:** una grotesca neutra y cálida, autoalojada como variable 400–600 (subconjuntos latin y latin-ext, `font-display: swap`, `font-synthesis: none`). Los títulos se aprietan con tracking negativo; el texto corrido se queda en 400. El nombre «pera» del logotipo va en minúsculas, 600, 19px (22px en la entrada), −0.035em.

### Hierarchy
- **Display** (600, clamp(34px, 4vw, 52px), 1.04, −0.04em): solo el titular de la pantalla de entrada.
- **Headline** (600, clamp(22px, 2.1vw, 26px), 1.2, −0.028em): título de cada pantalla, con `text-wrap: balance`.
- **Figure** (600, clamp(22px, 1.9vw, 27px), 1.15, −0.03em): cifras de la franja de KPI; 24px en tarjetas métricas.
- **Section** (600, 15px, −0.01em): título de la entrada de apartado («Datos de tu empresa», «Un perfil por persona»).
- **Title** (600, 14.5px): títulos de panel («Facturación acumulada del mes», «Hoy»); 13,5px en los títulos de grupo de un formulario.
- **Body** (400, 13.5px): navegación, filas, botones (500), campos. Celdas de tabla a 13px; descripción bajo el título de pantalla a 14px con máximo de 70ch; descripción de la entrada de apartado a 13,5px, interlínea 1,55, máximo 68ch.
- **Label** (500 o 400, 12.5–13px, color `muted`): cabeceras de tabla, etiquetas de campo, rótulos de KPI, rótulos de grupo de informes, insignias (12px).

### Named Rules
**The Three Weights Rule.** Solo 400, 500 y 600: es lo que carga la fuente. Ningún peso 700 o mayor en código nuevo.

**The Title Speaks Rule.** Un título no lleva rótulo encima: el título ya dice qué es, y la cabecera de la hoja, dónde estás. Los rótulos de tipo *eyebrow* están prohibidos y ocultos en toda la aplicación (`.eyebrow { display: none }`); no se escriben nuevos.

## Layout

Marco de dos piezas: barra lateral fija de 244px (redimensionable y plegable a modo compacto de solo iconos) sobre el fondo, y una hoja de contenido con un margen de 10px alrededor (sin margen izquierdo), filete de 1px y radio de 12px. La cabecera de la hoja es pegajosa, de 56px, con miga de pan, buscador Ctrl+K (hasta 360px) y botón de tema, sobre `surface` al 90% con desenfoque.

El contenido va en un máximo de 1440px con relleno de 28px arriba, 32px a los lados y 56px abajo. Las secciones de una pantalla se separan 24px; las rejillas de paneles, 16px (2/3 + 1/3 en Inicio). La franja de cuatro cifras comparte un único marco dividido por filetes verticales. Paneles con relleno de 16px × 20px.

Orden de lectura de un apartado: título de pantalla → pestañas (si las hay) → entrada de apartado (ilustración, para qué sirve, a la derecha un estado o acción) → contenido. Dentro de un formulario de dos columnas, los campos se agrupan por tema bajo un título de grupo que ocupa la fila entera y se separa del grupo anterior con un filete y 16px. Los módulos de informe se agrupan por área, con su rótulo encima y una rejilla de tres columnas (dos por debajo de 1180px, una por debajo de 680px).

Puntos de corte: 1180px (rejillas a menos columnas), 900px (la barra lateral pasa a cajón deslizante con velo y botón de menú; la entrada apila sus dos columnas), 680px (rellenos a 20px, acciones a ancho completo; la entrada de apartado apila ilustración, texto y acción) y 430px. Con `prefers-reduced-motion` se anulan transiciones y animaciones.

## Elevation & Depth

Plano por defecto. La profundidad se construye por tonos (fondo → hoja → superficie 2 → superficie 3) y por filetes de 1px; `--shadow-sm` vale `none` y los paneles declaran `box-shadow: none`. La entrada de apartado se distingue por tono (superficie 2), no por elevación. La sombra solo existe en lo que flota sobre la página.

### Shadow Vocabulary
- **Flotante** (`0 1px 2px rgba(0,0,0,.04), 0 12px 32px rgba(0,0,0,.08)`; oscuro `0 1px 2px rgba(0,0,0,.3), 0 12px 32px rgba(0,0,0,.45)`): avisos (toast) y barra lateral en cajón móvil.
- **Diálogo** (`0 24px 60–70px rgba(0,0,0,.16)`): buscador general y ventanas modales, sobre velo `rgba(0,0,0,.36)` (oscuro `.6`).
- **Pastilla activa** (`0 0 0 1px var(--line), 0 1px 2px rgba(0,0,0,.04)`): enlace activo de la barra lateral y pestaña activa; es un filete con un susurro, no una elevación.
- **Anillo seleccionado** (`0 0 0 1px var(--ink)`): tarjeta, módulo de informe o rol elegido.
- **Halo de foco** (`0 0 0 3px` `accent` al 18%): campos con foco.

### Named Rules
**The Only Floaters Cast Rule.** Si no se superpone a otra cosa, no tiene sombra.

## Shapes

Esquinas suaves y pocas: 6px para insignias, avatares de empresa y chips de rol; 8px para botones, campos, botones de icono y enlaces rápidos (7px los enlaces de navegación); 12px para la hoja, paneles, franja de KPI, tarjetas, módulos de informe y la entrada de apartado; píldora (999px) para contadores y tendencias; círculo para avatares de usuario, puntos de estado y la marca de módulo elegido. Todos los bordes son de 1px.

El símbolo es una pastilla de radio 6,5 sobre 24 con la silueta de una pera (cuello estrecho, cuerpo ancho, rabito de trazo 1,15 y una hoja), girada −10° y escalada 1,08. Mide 26px en la barra lateral, 30px en la entrada y 34px en el TPV.

Las ilustraciones comparten geometría: rectángulos con esquinas de 1,5–6, círculos y trazos de puntas y uniones redondeadas; nada de degradados ni sombras.

## Components

### Buttons
Contenidos y seguros: altura de 36px, peso 500, 13,5px.
- **Shape:** esquinas suaves (8px).
- **Primary:** relleno Índigo Pizarra con texto blanco (en oscuro, índigo claro con texto `on-strong` casi negro). Un solo botón primario por vista.
- **Hover / Focus:** cambio de fondo en 140ms `cubic-bezier(.2,.8,.2,1)`; al pulsar baja 1px; foco con contorno de 2px en `focus-ring` separado 2px.
- **Secondary / Ghost:** hoja con Filete Firme y tinta; hover a superficie 2 con borde `subtle`.
- **Danger:** hoja con texto rojo y filete rojo claro; hover a `danger-soft`.
- **Small:** 30px de alto, 12,5px. **Icon button:** 34px cuadrado, filete `line`, icono `muted` que pasa a tinta.

### Chips
- **Insignia de estado:** 22px de alto, radio 6px, 12px/500, punto de 6px en `currentColor` delante. Variantes neutra (superficie 2), éxito (Índigo Velo con Índigo Texto), aviso, peligro e info, cada una con su tono suave.
- **Chip de rol / código:** filete `line`, radio 6–7px, texto `ink-2`; sin relleno de color.

### Cards / Containers
- **Corner Style:** 12px.
- **Background:** Hoja.
- **Shadow Strategy:** ninguna (ver Elevation).
- **Border:** filete `line`; hover de tarjetas clicables a `line-strong` y superficie 2.
- **Internal Padding:** 16px × 20px en paneles; 14–18px en tarjetas métricas y módulos de informe.

### Inputs / Fields
- **Style:** hoja, Filete Firme, radio 8px, 38px de alto, 13,5px; hover a borde `subtle`.
- **Focus:** borde Índigo Pizarra y halo de 3px (`accent` al 18%).
- **Error / Disabled:** borde rojo con `aria-invalid`; deshabilitado en superficie 2 con texto `muted`. Etiqueta encima a 12,5px/500 en `ink-2`.
- **Grupos:** un formulario largo se parte en grupos con título propio («Datos fiscales», «Región y moneda»): 13,5px/600 en tinta, a fila completa, con filete superior de 1px y 16px de aire; el primer grupo, sin filete.

### Navigation
- **Barra lateral:** logotipo arriba; grupos General, Maestros y Operaciones con rótulo de 12px en `subtle`; enlaces de 34px, 13,5px/400 en `ink-2` con icono lucide en `muted`. Hover: velo de tinta al 5%. Activo: pastilla de hoja con filete, texto tinta 500. Notificaciones en píldora de tinta. Pie con usuario, idioma, versión y salir.
- **Pestañas:** grupo con filete sobre superficie 2; la activa es una pastilla de hoja con filete, como el enlace activo.
- **Móvil (≤900px):** cajón de hasta 300px sobre la hoja con sombra flotante y velo; botón de menú en la cabecera.

### Logotipo
Símbolo y nombre juntos. Pastilla en `ink`, pera, rabito y hoja en `surface`: en claro, pera blanca sobre negro; en oscuro, pera casi negra sobre blanco roto. El favicon es la misma figura con colores fijos (#0b0b0c y blanco). Siempre decorativo junto al nombre «pera» (`aria-hidden`).

### Ilustraciones de línea (signature)
Una familia de dibujos de línea que da a cada apartado una imagen reconocible sin añadir color.
- **Caja:** 96 × 72 (viewBox `0 0 96 72`); 80 × 60 en la cabecera de un bloque de Conexiones; 72 × 54 en la entrada de apartado en móvil. La de la entrada es la excepción: lienzo de 240 × 150 que llega a 300px de ancho.
- **Trazo:** 1,5 en `currentColor` (`ink-2`), puntas y uniones redondeadas, sin relleno por defecto.
- **Rellenos:** solo dos, ambos neutros: claro (`surface`) para el objeto en primer plano y oscuro (`surface-3`) para lo que queda detrás o el detalle.
- **Suelo:** una línea horizontal en `line-strong` cerca del borde inferior apoya cada dibujo.
- **Uso:** entrada de cada pestaña de Configuración (empresa, series, Veri*Factu, monedas, licencias), bloques de Conexiones (correo, AEAT), modos de Impresión e informes, Usuarios, estados vacíos y la pantalla de entrada. Siempre `aria-hidden`: el texto de al lado explica.

**The Two Fills Rule.** Una ilustración usa trazo de tinta 2, relleno `surface`, relleno `surface-3` y la línea de suelo, y nada más: ni índigo, ni colores de estado, ni degradados. Así cambian solas con el tema y se leen como una sola familia.

### Entrada de apartado
Abre cada apartado y responde «qué es esto y para qué sirve» antes del formulario.
- **Estructura:** rejilla de tres columnas: ilustración, texto (título en Section y una descripción en `muted` de 13,5px, máximo 68ch) y, opcional, a la derecha lo que convenga tener a mano (un estado, una acción).
- **Caja:** superficie 2 con filete `line`, radio 12px y relleno de 14px × 20px; 20px entre columnas.
- **Móvil (≤680px):** apila ilustración (72 × 54), texto y acción, con relleno de 14px × 16px.
- Una por apartado o pestaña, arriba del todo; no sustituye al título de la pantalla.

### Ayuda plegable
La explicación larga de cómo conseguir unos datos («Cómo conseguir estos datos») va en un desplegable: resumen de 13,5px/500 en `ink-2` con un chevrón dibujado que gira 90° en 160ms `cubic-bezier(.2,.8,.2,1)`. Está abierta mientras la conexión no está configurada y cerrada en cuanto lo está.

### Módulos de informe
Tarjetas de 12px con icono `muted`, título 14px/500, descripción 12,5px y una marca circular a la derecha; elegida, anillo de tinta de 1px y marca rellena de tinta. Se agrupan por área bajo un rótulo de 12,5px/500 en `muted`, con 8px dentro del grupo y 10px más entre grupos.

### Franja de cifras (signature)
Cuatro cifras dentro de un mismo marco de 12px dividido por filetes verticales. Cada cifra lleva su prueba: rótulo `muted` de 13px, cifra en Figure (índigo si es positiva, roja si es negativa), una línea fina de 34px con su evolución en el mes (actual en tinta 1,6px, anterior gris discontinuo) o un medidor de 6px con marca de objetivo, y el detalle que la explica a 12,5px.

## Do's and Don'ts

### Do:
- **Do** usar los tokens de la escala (`--bg`, `--surface`, `--line`, `--ink`, `--muted`…) y comprobar cada pantalla en claro y en oscuro.
- **Do** reservar el relleno índigo a una única acción principal por vista; el índigo solo vuelve a salir en datos positivos y en el foco.
- **Do** abrir cada apartado o pestaña con su entrada: ilustración, para qué sirve y, si hace falta, un estado o una acción a la derecha.
- **Do** dibujar las ilustraciones nuevas en la caja de 96 × 72, trazo 1,5, rellenos `surface` y `surface-3` y línea de suelo.
- **Do** agrupar los formularios largos con títulos de grupo y plegar la ayuda larga, cerrada cuando ya está configurado.
- **Do** separar con filetes de 1px y tonos de superficie antes que con sombras.
- **Do** marcar lo activo y lo seleccionado con tinta (pastilla con filete o anillo de 1px en `ink`).
- **Do** dibujar gráficas con la serie actual en tinta y la anterior en gris discontinuo.
- **Do** mantener ticket, etiquetas y QR en negro sobre blanco fijo, sea cual sea el tema.

### Don't:
- **Don't** usar verde en la marca ni en la interfaz: el verde se retiró.
- **Don't** poner color en el logotipo ni en las ilustraciones.
- **Don't** poner sombra a paneles ni tarjetas que no flotan.
- **Don't** meter iconos dentro de cuadritos de color ni usar el índigo como decoración.
- **Don't** usar los alias `--pear-*`, `--canvas` ni `--accent-mark` en código nuevo.
- **Don't** usar pesos de letra por encima de 600.
- **Don't** poner un rótulo pequeño (*eyebrow*) encima de un título.
