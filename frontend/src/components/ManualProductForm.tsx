import { useState, type FormEvent } from 'react'
import { ApiError, api, messageOf, type BaseUnit, type NewProduct, type Product } from '../api.ts'
import { checkBarcode } from '../barcode.ts'
import { baseUnitSymbol } from '../format.ts'
import { NUTRIENT_FIELDS, PortionRows, optionalNumber, parseNutrients, parsePortions, type PortionRow } from './productFields.tsx'

interface Props {
  /**
   * The normalized barcode a scan did not find, saved with the product. Without it the form has
   * an optional barcode field, for products added on their own.
   */
  scannedBarcode?: string
  /** The name typed before, when nothing matched it. */
  initialName?: string
  onCreated: (product: Product) => void
  /** The backend answered 409 for the scanned barcode: another product has it now. */
  onBarcodeTaken?: () => void
  onError: (message: string) => void
}

const CORE_FIELDS = NUTRIENT_FIELDS.filter((field) => field.core)

/**
 * Creates a product by hand: for a barcode that no provider knows, or on its own (fruit,
 * home-made food) with an optional barcode. The backend checks the ranges.
 */
export function ManualProductForm({ scannedBarcode, initialName = '', onCreated, onBarcodeTaken, onError }: Props) {
  const [name, setName] = useState(initialName)
  const [typedBarcode, setTypedBarcode] = useState('')
  const [brand, setBrand] = useState('')
  const [baseUnit, setBaseUnit] = useState<BaseUnit>('GRAM')
  const [nutrients, setNutrients] = useState<Record<string, string>>(
    Object.fromEntries(CORE_FIELDS.map(({ field }) => [field, ''])),
  )
  const [servingSize, setServingSize] = useState('')
  const [units, setUnits] = useState<PortionRow[]>([])
  const [saving, setSaving] = useState(false)

  const symbol = baseUnitSymbol(baseUnit)

  async function save(event: FormEvent) {
    event.preventDefault()
    if (name.trim() === '') {
      onError('Enter a name')
      return
    }
    const parsed = parseNutrients(nutrients)
    if (!parsed.ok) {
      onError(parsed.message)
      return
    }
    const values = parsed.nutrients
    const serving = optionalNumber(servingSize)
    if (serving === undefined || serving === 0) {
      onError('Serving size must be a number above 0')
      return
    }
    const portions = parsePortions(units, symbol)
    if (!portions.ok) {
      onError(portions.message)
      return
    }
    const namedUnits = portions.units.map(({ name: unitName, amount }) => ({ name: unitName, amount }))
    let barcode: string | null = scannedBarcode ?? null
    if (scannedBarcode === undefined && typedBarcode.trim() !== '') {
      const check = checkBarcode(typedBarcode)
      if (!check.ok) {
        onError(check.message)
        return
      }
      barcode = check.barcode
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
      if (error instanceof ApiError && error.status === 409 && scannedBarcode && onBarcodeTaken) {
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
      {scannedBarcode && <p className="empty">Barcode {scannedBarcode}</p>}
      <label>
        Name
        <input value={name} onChange={(event) => setName(event.target.value)} maxLength={255} required />
      </label>
      {scannedBarcode === undefined && (
        <label>
          Barcode (optional)
          <input value={typedBarcode} inputMode="numeric" autoComplete="off" placeholder="EAN-13, EAN-8 or UPC-A"
            onChange={(event) => setTypedBarcode(event.target.value)} />
        </label>
      )}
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
          {CORE_FIELDS.map(({ field, label, unit }) => (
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

      <PortionRows rows={units} symbol={symbol} onChange={setUnits} />

      <button type="submit" className="primary" disabled={saving}>Save product</button>
    </form>
  )
}
