// Client for the backend JSON API (see docs/api.md). Times are ISO-8601 instants in UTC.

export type Nutrient =
  | 'CALORIES'
  | 'PROTEIN'
  | 'FAT'
  | 'CARBOHYDRATES'
  | 'SALT'
  | 'WATER'
  | 'SUGARS'
  | 'SATURATED_FAT'
  | 'FIBER'

export type TargetStatus = 'NO_TARGET' | 'BELOW_MIN' | 'IN_RANGE' | 'ABOVE_MAX'

export interface NutrientSummary {
  nutrient: Nutrient
  consumed: number
  min: number | null
  max: number | null
  status: TargetStatus
  entriesWithoutValue: number
}

export interface DailySummary {
  date: string
  /** The zone days are counted in, such as "Europe/Warsaw". Show times in it. */
  timezone: string
  entryCount: number
  nutrients: NutrientSummary[]
}

export interface Unit {
  id: number
  name: string
  amount: number
}

export type BaseUnit = 'GRAM' | 'MILLILITER'

export interface Product {
  id: number
  name: string
  brand: string | null
  baseUnit: BaseUnit
  units: Unit[]
}

export interface EntryNutrients {
  calories: number | null
  protein: number | null
  fat: number | null
  carbohydrates: number | null
  salt: number | null
  water: number | null
}

export type ProductSummary = Omit<Product, 'units'>

export interface Entry {
  id: number
  consumedAt: string
  product: ProductSummary
  quantity: number
  unit: Unit | null
  amount: number
  mealLabel: string | null
  nutrients: EntryNutrients
}

export interface EntryUpdate {
  consumedAt: string
  quantity: number
  unitId: number | null
  mealLabel: string | null
}

/** An error answer of the API, with the reason the backend gave. */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

/** The message of a caught error, or the fallback. */
export function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const headers = new Headers(init?.headers)
  if (init?.body) {
    headers.set('Content-Type', 'application/json')
  }
  const response = await fetch(path, { ...init, headers })
  if (!response.ok) {
    let message = `Request failed (HTTP ${response.status})`
    try {
      const body = await response.json()
      if (typeof body?.message === 'string' && body.message) {
        message = body.message
      }
    } catch {
      // No JSON body: keep the generic message.
    }
    throw new ApiError(response.status, message)
  }
  if (response.status === 204) {
    return undefined as T
  }
  return response.json() as Promise<T>
}

export const api = {
  dailySummary: () => request<DailySummary>('/api/summary/daily'),
  todaysEntries: () => request<Entry[]>('/api/entries'),
  product: (id: number) => request<Product>(`/api/products/${id}`),
  water: () => request<Product>('/api/products/water'),
  addEntry: (productId: number, unitId: number) =>
    request<Entry>('/api/entries', { method: 'POST', body: JSON.stringify({ productId, unitId }) }),
  updateEntry: (id: number, update: EntryUpdate) =>
    request<Entry>(`/api/entries/${id}`, { method: 'PUT', body: JSON.stringify(update) }),
  deleteEntry: (id: number) => request<void>(`/api/entries/${id}`, { method: 'DELETE' }),
}
