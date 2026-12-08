import { vi } from 'vitest'
import type { DailySummary, Entry, Nutrient, NutrientSummary, Product } from './api.ts'

/** Test helpers: sample API data and a fake `fetch` that answers by method and path. */

export function nutrientLine(nutrient: Nutrient, consumed: number, extra: Partial<NutrientSummary> = {}): NutrientSummary {
  return { nutrient, consumed, min: null, max: null, status: 'NO_TARGET', entriesWithoutValue: 0, ...extra }
}

export const SUMMARY: DailySummary = {
  date: '2026-12-07',
  timezone: 'Europe/Warsaw',
  entryCount: 2,
  nutrients: [
    nutrientLine('CALORIES', 1650, { min: 1800, max: 2200, status: 'BELOW_MIN' }),
    nutrientLine('PROTEIN', 100, { min: 120, status: 'BELOW_MIN' }),
    nutrientLine('FAT', 50),
    nutrientLine('CARBOHYDRATES', 150),
    nutrientLine('SALT', 6.5, { max: 5, status: 'ABOVE_MAX' }),
    nutrientLine('WATER', 1250, { min: 2000, status: 'BELOW_MIN', entriesWithoutValue: 2 }),
    nutrientLine('SUGARS', 30),
    nutrientLine('SATURATED_FAT', 10),
    nutrientLine('FIBER', 12),
  ],
}

export const CHEESE_ENTRY: Entry = {
  id: 7,
  consumedAt: '2026-12-07T07:30:00Z',
  product: { id: 12, name: 'Cheese', brand: null, baseUnit: 'GRAM' },
  quantity: 2,
  unit: { id: 31, name: 'slice', amount: 20 },
  amount: 40,
  mealLabel: 'breakfast',
  nutrients: { calories: 140, protein: 10, fat: 10.8, carbohydrates: 0.6, salt: 0.72, water: null },
}

export const CHEESE: Product = {
  id: 12,
  name: 'Cheese',
  brand: null,
  baseUnit: 'GRAM',
  units: [
    { id: 31, name: 'slice', amount: 20 },
    { id: 32, name: 'block', amount: 200 },
  ],
}

export const WATER: Product = {
  id: 1,
  name: 'Water',
  brand: null,
  baseUnit: 'MILLILITER',
  units: [
    { id: 2, name: 'glass', amount: 250 },
    { id: 3, name: 'bottle', amount: 500 },
  ],
}

type Handler = (body: unknown) => { status?: number; body?: unknown }

/** Installs a fake fetch. Keys are "METHOD /path". Unknown routes answer 404. */
export function mockApi(routes: Record<string, Handler | unknown>) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${String(input)}`
    const route = routes[key]
    if (route === undefined) {
      return new Response(JSON.stringify({ message: `No route for ${key}` }), { status: 404 })
    }
    const answer =
      typeof route === 'function'
        ? (route as Handler)(typeof init?.body === 'string' ? JSON.parse(init.body) : init?.body)
        : { body: route }
    const status = answer.status ?? 200
    return new Response(status === 204 ? null : JSON.stringify(answer.body ?? null), { status })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

/** The calls the fake fetch got, as "METHOD /path". */
export function calls(fetchMock: ReturnType<typeof mockApi>): string[] {
  return fetchMock.mock.calls.map(([input, init]) => `${init?.method ?? 'GET'} ${String(input)}`)
}
