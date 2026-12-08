import { useState, type FormEvent } from 'react'
import { ApiError, api, messageOf, type BaseUnit, type NewProduct, type Product } from '../api.ts'
import { baseUnitSymbol } from '../format.ts'

interface Props {
  /** The normalized barcode the scan did not find. Saved with the product. */
  barcode: string | null
  onCreated: (product: Product) => void
  /** The backend answered 409: another product has the barcode now. */
  onBarcodeTaken: () => void
  onError: (message: string) => void
}

type NutrientField = 'caloriesPer100' | 'proteinPer100' | 'fatPer100' | 'carbohydratesPer100' | 'saltPer100'

const NUTRIENT_FIELDS: { field: NutrientField; label: string; unit: string }[] = [
  { field: 'caloriesPer100', label: 'Calories', unit: 'kcal' },
  { field: 'proteinPer100', label: 'Protein', unit: 'g' },
  { field: 'fatPer100', label: 'Fat', unit: 'g' },
  { field: 'carbohydratesPer100', label: 'Carbohydrates', unit: 'g' },
  { field: 'saltPer100', label: 'Salt', unit: 'g' },
]

interface UnitRow {
  key: number
  name: string
  amount: string
}

/** Empty is null. Anything else must be a number of at least 0. */
function optionalNumber(value: string): number | null | undefined {
  if (value.trim() === '') {
    return null
  }
  const number = Number(value)
  return Number.isFinite(number) && number >= 0 ? number : undefined
}

/** Creates a product by hand, for a barcode that no provider knows. The backend checks the ranges. */
export function ManualProductForm({ barcode, onCreated, onBarcodeTaken, onError }: Props) {
  const [name, setName] = useState('')
  const [brand, setBrand] = useState('')
  const [baseUnit, setBaseUnit] = useState<BaseUnit>('GRAM')
  const [nutrients, setNutrients] = useState<Record<NutrientField, string>>({
    caloriesPer100: '',
    proteinPer100: '',
    fatPer100: '',
    carbohydratesPer100: '',
    saltPer100: '',
  })
  const [servingSize, setServingSize] = useState('')
  const [units, setUnits] = useState<UnitRow[]>([])
  const [nextKey, setNextKey] = useState(0)
  const [saving, setSaving] = useState(false)

  const symbol = baseUnitSymbol(baseUnit)

  function addUnit() {
    setUnits([...units, { key: nextKey, name: '', amount: '' }])
    setNextKey(nextKey + 1)
  }

  function changeUnit(key: number, change: Partial<UnitRow>) {
    setUnits(units.map((unit) => (unit.key === key ? { ...unit, ...change } : unit)))
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (name.trim() === '') {
      onError('Enter a name')
      return
    }
    const values: Partial<Record<NutrientField, number | null>> = {}
    for (const { field, label } of NUTRIENT_FIELDS) {
      const value = optionalNumber(nutrients[field])
      if (value === undefined) {
        onError(`${label} must be a number of at least 0`)
        return
      }
      values[field] = value
    }
    const serving = optionalNumber(servingSize)
    if (serving === undefined || serving === 0) {
      onError('Serving size must be a number above 0')
      return
    }
    const namedUnits = []
    for (const unit of units) {
      if (unit.name.trim() === '' && unit.amount.trim() === '') {
        continue
      }
      const amount = Number(unit.amount)
      if (unit.name.trim() === '' || !Number.isFinite(amount) || amount <= 0) {
        onError(`Each portion needs a name and an amount in ${symbol} above 0`)
        return
      }
      namedUnits.push({ name: unit.name.trim(), amount })
    }

    const product: NewProduct = {
      name: name.trim(),
      brand: brand.trim() || null,
      barcode,
      baseUnit,
      caloriesPer100: values.caloriesPer100 ?? null,
      proteinPer100: values.proteinPer100 ?? null,
      fatPer100: values.fatPer100 ?? null,
      carbohydratesPer100: values.carbohydratesPer100 ?? null,
      saltPer100: values.saltPer100 ?? null,
      servingSize: serving,
      units: namedUnits,
    }
    setSaving(true)
    try {
      onCreated(await api.createProduct(product))
    } catch (error) {
      if (error instanceof ApiError && error.status === 409 && barcode) {
        // Another product got this barcode meanwhile (for example from another phone): look it up again.
        onBarcodeTaken()
        return
      }
      onError(messageOf(error, 'Could not save the product'))
      setSaving(false)
    }
  }

  return (
    <form className="stack" onSubmit={save} aria-label="New product">
      {barcode && <p className="empty">Barcode {barcode}</p>}
      <label>
        Name
        <input value={name} onChange={(event) => setName(event.target.value)} maxLength={255} required />
      </label>
      <label>
        Brand (optional)
        <input value={brand} onChange={(event) => setBrand(event.target.value)} maxLength={255} />
      </label>
      <label>
        Measured in
        <select value={baseUnit} onChange={(event) => setBaseUnit(event.target.value as BaseUnit)}>
          <option value="GRAM">grams (solid food)</option>
          <option value="MILLILITER">milliliters (drinks)</option>
        </select>
      </label>

      <fieldset>
        <legend>Per 100 {symbol}, as on the label</legend>
        <div className="field-grid">
          {NUTRIENT_FIELDS.map(({ field, label, unit }) => (
            <label key={field}>
              {label} ({unit})
              <input type="number" inputMode="decimal" min="0" step="any" value={nutrients[field]}
                onChange={(event) => setNutrients({ ...nutrients, [field]: event.target.value })} />
            </label>
          ))}
        </div>
      </fieldset>

      <label>
        Serving size in {symbol} (optional)
        <input type="number" inputMode="decimal" min="0" step="any" value={servingSize}
          onChange={(event) => setServingSize(event.target.value)} />
      </label>

      <fieldset>
        <legend>Named portions (optional)</legend>
        {units.map((unit, index) => (
          <div key={unit.key} className="unit-row">
            <label>
              Portion {index + 1} name
              <input value={unit.name} placeholder="slice" maxLength={100}
                onChange={(event) => changeUnit(unit.key, { name: event.target.value })} />
            </label>
            <label>
              Portion {index + 1} in {symbol}
              <input type="number" inputMode="decimal" min="0.001" step="any" value={unit.amount}
                onChange={(event) => changeUnit(unit.key, { amount: event.target.value })} />
            </label>
            <button type="button" className="danger" aria-label={`Remove portion ${index + 1}`}
              onClick={() => setUnits(units.filter((other) => other.key !== unit.key))}>
              ×
            </button>
          </div>
        ))}
        <button type="button" onClick={addUnit}>+ Add a portion</button>
      </fieldset>

      <button type="submit" className="primary" disabled={saving}>Save product</button>
    </form>
  )
}
