import { useEffect, useState, type FormEvent } from 'react'
import { api, messageOf, type ProductDetails } from '../api.ts'
import { baseUnitSymbol } from '../format.ts'
import {
  NUTRIENT_FIELDS,
  PortionRows,
  optionalNumber,
  parseNutrients,
  parsePortions,
  type NutrientField,
  type PortionRow,
} from './productFields.tsx'

interface Props {
  productId: number
  onSaved: () => void
}

function toField(value: number | null): string {
  return value === null ? '' : String(value)
}

/**
 * Edits a product's name, brand, nutrients, serving size and named portions
 * (`PUT /api/products/{id}`). The base unit and the barcode stay as they are.
 */
export function ProductEditForm({ productId, onSaved }: Props) {
  const [product, setProduct] = useState<ProductDetails | null>(null)
  const [name, setName] = useState('')
  const [brand, setBrand] = useState('')
  const [nutrients, setNutrients] = useState<Record<string, string>>({})
  const [servingSize, setServingSize] = useState('')
  const [units, setUnits] = useState<PortionRow[]>([])
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    setProduct(null)
    setError(null)
    api
      .productDetails(productId)
      .then((loaded) => {
        if (!active) {
          return
        }
        setProduct(loaded)
        setName(loaded.name)
        setBrand(loaded.brand ?? '')
        setNutrients(Object.fromEntries(NUTRIENT_FIELDS.map(({ field }) => [field, toField(loaded[field])])))
        setServingSize(toField(loaded.servingSize))
        setUnits(loaded.units.map((unit, key) => ({ key, id: unit.id, name: unit.name, amount: String(unit.amount) })))
      })
      .catch((caught) => active && setError(messageOf(caught, 'Could not load the product')))
    return () => {
      active = false
    }
  }, [productId])

  if (!product) {
    return error ? (
      <div className="banner error" role="alert">{error}</div>
    ) : (
      <p className="empty">Loading the product…</p>
    )
  }

  if (product.source === 'BUILTIN') {
    return (
      <section className="card stack">
        <p className="empty">{product.name} is built in and cannot be edited.</p>
      </section>
    )
  }

  const symbol = baseUnitSymbol(product.baseUnit)

  async function save(event: FormEvent) {
    event.preventDefault()
    if (name.trim() === '') {
      setError('Enter a name')
      return
    }
    const parsed = parseNutrients(nutrients)
    if (!parsed.ok) {
      setError(parsed.message)
      return
    }
    const serving = optionalNumber(servingSize)
    if (serving === undefined || serving === 0) {
      setError('Serving size must be a number above 0')
      return
    }
    const portions = parsePortions(units, symbol)
    if (!portions.ok) {
      setError(portions.message)
      return
    }
    const values = parsed.nutrients as Record<NutrientField, number | null>
    setSaving(true)
    setError(null)
    try {
      await api.updateProduct(productId, {
        name: name.trim(),
        brand: brand.trim() || null,
        caloriesPer100: values.caloriesPer100,
        proteinPer100: values.proteinPer100,
        fatPer100: values.fatPer100,
        carbohydratesPer100: values.carbohydratesPer100,
        saltPer100: values.saltPer100,
        waterPer100: values.waterPer100,
        sugarsPer100: values.sugarsPer100,
        saturatedFatPer100: values.saturatedFatPer100,
        fiberPer100: values.fiberPer100,
        servingSize: serving,
        units: portions.units,
      })
      onSaved()
    } catch (caught) {
      setError(messageOf(caught, 'Could not save the product'))
      setSaving(false)
    }
  }

  function nutrientInput(field: NutrientField, label: string, unit: string) {
    return (
      <label key={field}>
        {label} ({unit})
        <input type="number" inputMode="decimal" min="0" step="any" value={nutrients[field] ?? ''}
          onChange={(event) => setNutrients({ ...nutrients, [field]: event.target.value })} />
      </label>
    )
  }

  return (
    <form className="card stack" onSubmit={save} aria-label={`Edit ${product.name}`}>
      <p className="banner warning">
        Past entries of this product change too: their nutrients are computed from the values saved here.
      </p>
      {error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={() => setError(null)} aria-label="Dismiss">×</button>
        </div>
      )}
      <p className="empty">
        {product.barcode ? `Barcode ${product.barcode}. ` : 'No barcode. '}
        Measured in {product.baseUnit === 'GRAM' ? 'grams' : 'milliliters'}, which cannot change.
      </p>
      <label>
        Name
        <input value={name} onChange={(event) => setName(event.target.value)} maxLength={255} required />
      </label>
      <label>
        Brand (optional)
        <input value={brand} onChange={(event) => setBrand(event.target.value)} maxLength={255} />
      </label>

      <fieldset>
        <legend>Per 100 {symbol}, as on the label</legend>
        <div className="field-grid">
          {NUTRIENT_FIELDS.filter((field) => field.core).map(({ field, label, unit }) => nutrientInput(field, label, unit))}
        </div>
      </fieldset>
      <fieldset>
        <legend>Other nutrients per 100 {symbol} (optional)</legend>
        <div className="field-grid">
          {NUTRIENT_FIELDS.filter((field) => !field.core).map(({ field, label, unit }) => nutrientInput(field, label, unit))}
        </div>
      </fieldset>

      <label>
        Serving size in {symbol} (optional)
        <input type="number" inputMode="decimal" min="0" step="any" value={servingSize}
          onChange={(event) => setServingSize(event.target.value)} />
      </label>

      <PortionRows rows={units} symbol={symbol} onChange={setUnits} />
      <p className="empty">A portion that entries use cannot be removed. A new amount changes those entries.</p>

      <button type="submit" className="primary" disabled={saving}>{saving ? 'Saving…' : 'Save product'}</button>
    </form>
  )
}
