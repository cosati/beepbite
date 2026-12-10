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

/** A daily target. A null bound is not set. */
export interface Target {
  nutrient: Nutrient
  min: number | null
  max: number | null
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

/** Per 100 g or 100 ml, null when unknown. */
export interface NutrientValues {
  caloriesPer100: number | null
  proteinPer100: number | null
  fatPer100: number | null
  carbohydratesPer100: number | null
  saltPer100: number | null
  waterPer100: number | null
  sugarsPer100: number | null
  saturatedFatPer100: number | null
  fiberPer100: number | null
}

/** A product with all its values, as `GET /api/products/{id}` answers it. */
export interface ProductDetails extends Product, NutrientValues {
  barcode: string | null
  source: string
  servingSize: number | null
  incomplete: boolean
  userEdited: boolean
}

/** The new values of a product. Units with an `id` are kept, without one added, left out removed. */
export interface ProductUpdate extends NutrientValues {
  name: string
  brand: string | null
  servingSize: number | null
  units: { id: number | null; name: string; amount: number }[]
}

export interface ProductListItem {
  id: number
  barcode: string | null
  name: string
  brand: string | null
  source: string
  baseUnit: BaseUnit
  caloriesPer100: number | null
  userEdited: boolean
  builtin: boolean
}

export interface ProductPage {
  items: ProductListItem[]
  page: number
  size: number
  hasMore: boolean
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

export interface NewEntry {
  productId: number
  /** Without it the backend uses one unit (with `unitId`) or the default portion. */
  quantity?: number
  /** Null or missing means g or ml. */
  unitId?: number | null
}

export interface DefaultPortion {
  quantity: number
  unitId: number | null
  unitName: string | null
  amount: number
}

export type ScanSource = 'MANUAL' | 'PHOTO'

export type ScanResultKind = 'KNOWN' | 'NEW' | 'NOT_FOUND' | 'ERROR' | 'NO_BARCODE'

/** The product as a scan answers it. Nutrients are per 100 g or 100 ml, null when unknown. */
export interface ScannedProduct {
  id: number
  name: string
  brand: string | null
  baseUnit: BaseUnit
  caloriesPer100: number | null
  proteinPer100: number | null
  fatPer100: number | null
  carbohydratesPer100: number | null
  saltPer100: number | null
  waterPer100: number | null
  servingSize: number | null
  incomplete: boolean
}

export interface ScanResult {
  result: ScanResultKind
  /** The normalized code. Null for `NO_BARCODE`. */
  barcode: string | null
  /** Set for `KNOWN` and `NEW`. */
  product: ScannedProduct | null
}

export interface NewProduct {
  name: string
  brand: string | null
  barcode: string | null
  baseUnit: BaseUnit
  caloriesPer100: number | null
  proteinPer100: number | null
  fatPer100: number | null
  carbohydratesPer100: number | null
  saltPer100: number | null
  servingSize: number | null
  units: { name: string; amount: number }[]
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
  // A FormData body sets its own multipart content type.
  if (typeof init?.body === 'string') {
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
  /** Without a date (YYYY-MM-DD), today in the configured zone. */
  dailySummary: (date: string | null = null) =>
    request<DailySummary>(date ? `/api/summary/daily?date=${date}` : '/api/summary/daily'),
  /** The entries of one day, oldest first. Without a date, today in the configured zone. */
  entries: (date: string | null = null) => request<Entry[]>(date ? `/api/entries?date=${date}` : '/api/entries'),
  product: (id: number) => request<Product>(`/api/products/${id}`),
  productDetails: (id: number) => request<ProductDetails>(`/api/products/${id}`),
  /** Newest first. An empty query lists every product. */
  products: (query: string, page: number) =>
    request<ProductPage>(`/api/products?query=${encodeURIComponent(query)}&page=${page}`),
  /** The first products matching a typed name, for suggestions. */
  suggestions: (query: string, size: number) =>
    request<ProductPage>(`/api/products?query=${encodeURIComponent(query)}&page=0&size=${size}`),
  updateProduct: (id: number, update: ProductUpdate) =>
    request<ProductDetails>(`/api/products/${id}`, { method: 'PUT', body: JSON.stringify(update) }),
  water: () => request<Product>('/api/products/water'),
  defaultPortion: (productId: number) => request<DefaultPortion>(`/api/products/${productId}/default-portion`),
  createProduct: (product: NewProduct) =>
    request<Product>('/api/products', { method: 'POST', body: JSON.stringify(product) }),
  scan: (barcode: string, source: ScanSource) =>
    request<ScanResult>('/api/scans', { method: 'POST', body: JSON.stringify({ barcode, source }) }),
  scanPhoto: (photo: File) => {
    const form = new FormData()
    form.append('photo', photo)
    return request<ScanResult>('/api/scans/photo', { method: 'POST', body: form })
  },
  addEntry: (entry: NewEntry) =>
    request<Entry>('/api/entries', { method: 'POST', body: JSON.stringify(entry) }),
  updateEntry: (id: number, update: EntryUpdate) =>
    request<Entry>(`/api/entries/${id}`, { method: 'PUT', body: JSON.stringify(update) }),
  deleteEntry: (id: number) => request<void>(`/api/entries/${id}`, { method: 'DELETE' }),
  dailyTargets: () => request<Target[]>('/api/targets/daily'),
  setDailyTarget: (nutrient: Nutrient, min: number | null, max: number | null) =>
    request<Target>(`/api/targets/daily/${nutrient}`, { method: 'PUT', body: JSON.stringify({ min, max }) }),
}
