// Si es de día o de noche según el reloj del ordenador y su zona horaria, sin pedir la ubicación.
// Al calcularse por la posición del sol, el horario de verano y el de invierno salen solos.

/** Ciudad de referencia de las zonas más usadas: [latitud, longitud]. */
const PLACES: Record<string, [number, number]> = {
  'Europe/Madrid': [40.4, -3.7], 'Atlantic/Canary': [28.1, -15.4], 'Africa/Ceuta': [35.9, -5.3],
  'Europe/Lisbon': [38.7, -9.1], 'Europe/Andorra': [42.5, 1.5], 'Europe/Paris': [48.9, 2.4], 'Europe/London': [51.5, -0.1],
  'Europe/Rome': [41.9, 12.5], 'Europe/Berlin': [52.5, 13.4],
  'America/Mexico_City': [19.4, -99.1], 'America/Bogota': [4.7, -74.1], 'America/Lima': [-12, -77],
  'America/Santiago': [-33.4, -70.7], 'America/Argentina/Buenos_Aires': [-34.6, -58.4], 'America/New_York': [40.7, -74],
}

export function currentPlace(now = new Date()): [number, number] {
  const known = PLACES[Intl.DateTimeFormat().resolvedOptions().timeZone]
  if (known) return known
  // Zona desconocida: la longitud sale de la hora de invierno y el hemisferio, de cuándo adelanta el reloj.
  const january = -new Date(now.getFullYear(), 0, 1).getTimezoneOffset()
  const july = -new Date(now.getFullYear(), 6, 1).getTimezoneOffset()
  return [january > july ? -35 : 40, Math.min(january, july) / 4]
}

/** El sol está por debajo del horizonte (con el margen habitual de la puesta de sol). */
export function isNight(now: Date, [latitude, longitude]: [number, number]) {
  const rad = Math.PI / 180
  const days = now.getTime() / 86_400_000 - 10_957.5 // Días desde el 1 de enero de 2000 a mediodía.
  const anomaly = (357.529 + 0.98560028 * days) * rad
  const ecliptic = (280.459 + 0.98564736 * days + 1.915 * Math.sin(anomaly) + 0.02 * Math.sin(2 * anomaly)) * rad
  const tilt = 23.439 * rad
  const ascension = Math.atan2(Math.cos(tilt) * Math.sin(ecliptic), Math.cos(ecliptic))
  const declination = Math.asin(Math.sin(tilt) * Math.sin(ecliptic))
  const hourAngle = (280.46062 + 360.98564737 * days + longitude) * rad - ascension
  const height = Math.asin(Math.sin(latitude * rad) * Math.sin(declination) + Math.cos(latitude * rad) * Math.cos(declination) * Math.cos(hourAngle))
  return height < -0.833 * rad
}
