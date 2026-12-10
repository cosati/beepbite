import type { BaseUnit, Entry, Nutrient } from './api.ts'

/** The nutrients the dashboard shows, in this order. */
export const DASHBOARD_NUTRIENTS: Nutrient[] = ['CALORIES', 'PROTEIN', 'FAT', 'CARBOHYDRATES', 'SALT', 'WATER']

export const NUTRIENT_LABELS: Record<Nutrient, string> = {
  CALORIES: 'Calories',
  PROTEIN: 'Protein',
  FAT: 'Fat',
  CARBOHYDRATES: 'Carbohydrates',
  SALT: 'Salt',
  WATER: 'Water',
  SUGARS: 'Sugars',
  SATURATED_FAT: 'Saturated fat',
  FIBER: 'Fiber',
}

/** Calories in kcal, water in ml (1 g of water is 1 ml), everything else in g. */
export function nutrientUnit(nutrient: Nutrient): string {
  if (nutrient === 'CALORIES') {
    return 'kcal'
  }
  return nutrient === 'WATER' ? 'ml' : 'g'
}

/** A number with at most `digits` decimals, without trailing zeros. */
export function formatNumber(value: number, digits = 1): string {
  return value.toLocaleString('en', { maximumFractionDigits: digits })
}

export function baseUnitSymbol(baseUnit: BaseUnit): string {
  return baseUnit === 'GRAM' ? 'g' : 'ml'
}

/** "350 kcal / 100 g", or "? kcal" when the calories are not known. */
export function formatKcalPer100(caloriesPer100: number | null, baseUnit: BaseUnit): string {
  return caloriesPer100 === null
    ? '? kcal'
    : `${formatNumber(caloriesPer100, 0)} kcal / 100 ${baseUnitSymbol(baseUnit)}`
}

/** "2 slice (40 g)" or "150 g". */
export function formatPortion(entry: Entry): string {
  const symbol = baseUnitSymbol(entry.product.baseUnit)
  if (entry.unit) {
    return `${formatNumber(entry.quantity, 3)} ${entry.unit.name} (${formatNumber(entry.amount)} ${symbol})`
  }
  return `${formatNumber(entry.quantity, 3)} ${symbol}`
}

// Times are shown and edited in the configured zone (`timezone` of the daily summary), not the
// browser's, so an entry appears on the day the backend counts it.

/** Wall-clock fields of an instant in a zone. */
function wallClock(epochMillis: number, zone: string) {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).formatToParts(new Date(epochMillis))
  const field = (type: Intl.DateTimeFormatPartTypes) => parts.find((part) => part.type === type)?.value ?? '00'
  return {
    year: field('year'),
    month: field('month'),
    day: field('day'),
    hour: field('hour'),
    minute: field('minute'),
    second: field('second'),
  }
}

/** How far the zone's wall clock is ahead of UTC at an instant, in milliseconds. */
function zoneOffset(epochMillis: number, zone: string): number {
  const wall = wallClock(epochMillis, zone)
  const wallAsUtc = Date.UTC(+wall.year, +wall.month - 1, +wall.day, +wall.hour, +wall.minute, +wall.second)
  return wallAsUtc - Math.floor(epochMillis / 1000) * 1000
}

/** Time of day in the zone, such as "07:30". */
export function formatTime(instant: string, zone: string): string {
  const wall = wallClock(Date.parse(instant), zone)
  return `${wall.hour}:${wall.minute}`
}

/** The value for an `<input type="datetime-local">`, in the zone. */
export function toLocalInput(instant: string, zone: string): string {
  const wall = wallClock(Date.parse(instant), zone)
  return `${wall.year}-${wall.month}-${wall.day}T${wall.hour}:${wall.minute}`
}

/** Back from an `<input type="datetime-local">` value in the zone to a UTC instant. */
export function fromLocalInput(value: string, zone: string): string {
  const [date, time] = value.split('T')
  const [year, month, day] = date.split('-').map(Number)
  const [hour, minute] = time.split(':').map(Number)
  const wallAsUtc = Date.UTC(year, month - 1, day, hour, minute)
  // The offset depends on the instant (summer time), so correct the first guess once.
  const guess = wallAsUtc - zoneOffset(wallAsUtc, zone)
  return new Date(wallAsUtc - zoneOffset(guess, zone)).toISOString()
}

/** Today's date in the zone, as YYYY-MM-DD. */
export function todayIn(zone: string, now = Date.now()): string {
  const wall = wallClock(now, zone)
  return `${wall.year}-${wall.month}-${wall.day}`
}

/** A real calendar date written as YYYY-MM-DD (not 2026-02-30). */
export function isCalendarDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return false
  }
  const [year, month, day] = value.split('-').map(Number)
  const date = new Date(Date.UTC(year, month - 1, day))
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
}

/** The YYYY-MM-DD date `days` days later (or earlier when negative). */
export function addDays(date: string, days: number): string {
  const [year, month, day] = date.split('-').map(Number)
  return new Date(Date.UTC(year, month - 1, day + days)).toISOString().slice(0, 10)
}

/** A calendar date such as "Monday 7 December". */
export function formatDay(date: string): string {
  return new Date(`${date}T12:00:00Z`).toLocaleDateString('en-GB', {
    timeZone: 'UTC',
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  })
}
