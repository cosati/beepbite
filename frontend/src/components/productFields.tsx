import type { NutrientValues } from '../api.ts'

/** Form pieces shared by the new-product and edit-product forms. */

export type NutrientField = keyof NutrientValues

/** Nutrients per 100 g or ml. `core` ones are on the new-product form, the edit form shows all. */
export const NUTRIENT_FIELDS: { field: NutrientField; label: string; unit: string; core: boolean }[] = [
  { field: 'caloriesPer100', label: 'Calories', unit: 'kcal', core: true },
  { field: 'proteinPer100', label: 'Protein', unit: 'g', core: true },
  { field: 'fatPer100', label: 'Fat', unit: 'g', core: true },
  { field: 'carbohydratesPer100', label: 'Carbohydrates', unit: 'g', core: true },
  { field: 'saltPer100', label: 'Salt', unit: 'g', core: true },
  { field: 'sugarsPer100', label: 'Sugars', unit: 'g', core: false },
  { field: 'saturatedFatPer100', label: 'Saturated fat', unit: 'g', core: false },
  { field: 'fiberPer100', label: 'Fiber', unit: 'g', core: false },
  { field: 'waterPer100', label: 'Water', unit: 'g', core: false },
]

/** Empty is null. Anything else must be a number of at least 0. */
export function optionalNumber(value: string): number | null | undefined {
  if (value.trim() === '') {
    return null
  }
  const number = Number(value)
  return Number.isFinite(number) && number >= 0 ? number : undefined
}

/** The nutrient fields as numbers, or the message for the first one that is not a number. */
export function parseNutrients(
  values: Partial<Record<NutrientField, string>>,
): { ok: true; nutrients: Partial<Record<NutrientField, number | null>> } | { ok: false; message: string } {
  const nutrients: Partial<Record<NutrientField, number | null>> = {}
  for (const { field, label } of NUTRIENT_FIELDS) {
    if (values[field] === undefined) {
      continue
    }
    const value = optionalNumber(values[field])
    if (value === undefined) {
      return { ok: false, message: `${label} must be a number of at least 0` }
    }
    nutrients[field] = value
  }
  return { ok: true, nutrients }
}

/** A named portion being edited. `id` is set for a unit the product already has. */
export interface PortionRow {
  key: number
  id: number | null
  name: string
  amount: string
}

/** The filled-in portions, or a message. Rows with neither a name nor an amount are skipped. */
export function parsePortions(
  rows: PortionRow[],
  symbol: string,
): { ok: true; units: { id: number | null; name: string; amount: number }[] } | { ok: false; message: string } {
  const units = []
  for (const row of rows) {
    if (row.id === null && row.name.trim() === '' && row.amount.trim() === '') {
      continue
    }
    const amount = Number(row.amount)
    if (row.name.trim() === '' || row.amount.trim() === '' || !Number.isFinite(amount) || amount <= 0) {
      return { ok: false, message: `Each portion needs a name and an amount in ${symbol} above 0` }
    }
    units.push({ id: row.id, name: row.name.trim(), amount })
  }
  return { ok: true, units }
}

interface PortionRowsProps {
  rows: PortionRow[]
  symbol: string
  onChange: (rows: PortionRow[]) => void
}

/** Named portions such as "slice = 20 g": change, remove and add. */
export function PortionRows({ rows, symbol, onChange }: PortionRowsProps) {
  function change(key: number, update: Partial<PortionRow>) {
    onChange(rows.map((row) => (row.key === key ? { ...row, ...update } : row)))
  }

  function add() {
    const nextKey = rows.reduce((max, row) => Math.max(max, row.key), -1) + 1
    onChange([...rows, { key: nextKey, id: null, name: '', amount: '' }])
  }

  return (
    <fieldset>
      <legend>Named portions (optional)</legend>
      {rows.map((row, index) => (
        <div key={row.key} className="unit-row">
          <label>
            Portion {index + 1} name
            <input value={row.name} placeholder="slice" maxLength={100}
              onChange={(event) => change(row.key, { name: event.target.value })} />
          </label>
          <label>
            Portion {index + 1} in {symbol}
            <input type="number" inputMode="decimal" min="0.001" step="any" value={row.amount}
              onChange={(event) => change(row.key, { amount: event.target.value })} />
          </label>
          <button type="button" className="danger" aria-label={`Remove portion ${index + 1}`}
            onClick={() => onChange(rows.filter((other) => other.key !== row.key))}>
            ×
          </button>
        </div>
      ))}
      <button type="button" onClick={add}>+ Add a portion</button>
    </fieldset>
  )
}
