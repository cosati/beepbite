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

export function nutrientUnit(nutrient: Nutrient): string {
  return nutrient === 'CALORIES' ? 'kcal' : 'g'
}

/** A number with at most `digits` decimals, without trailing zeros. */
export function formatNumber(value: number, digits = 1): string {
  return value.toLocaleString('en', { maximumFractionDigits: digits })
}

export function baseUnitSymbol(baseUnit: BaseUnit): string {
  return baseUnit === 'GRAM' ? 'g' : 'ml'
}

/** "2 slice (40 g)" or "150 g". */
export function formatPortion(entry: Entry): string {
  const symbol = baseUnitSymbol(entry.product.baseUnit)
  if (entry.unit) {
    return `${formatNumber(entry.quantity, 3)} ${entry.unit.name} (${formatNumber(entry.amount)} ${symbol})`
  }
  return `${formatNumber(entry.quantity, 3)} ${symbol}`
}

/** Time of day in the browser's zone, such as "07:30". */
export function formatTime(instant: string): string {
  return new Date(instant).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
}

/** The value for an `<input type="datetime-local">`, in the browser's zone. */
export function toLocalInput(instant: string): string {
  const date = new Date(instant)
  const pad = (n: number) => String(n).padStart(2, '0')
  return (
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` +
    `T${pad(date.getHours())}:${pad(date.getMinutes())}`
  )
}

/** Back from an `<input type="datetime-local">` value to a UTC instant. */
export function fromLocalInput(value: string): string {
  return new Date(value).toISOString()
}
