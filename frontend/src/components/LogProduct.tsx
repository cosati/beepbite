import { useEffect, useState, type FormEvent } from 'react'
import { api, messageOf, type Product } from '../api.ts'
import { baseUnitSymbol, formatNumber } from '../format.ts'

interface Props {
  productId: number
  onLogged: () => void
  onError: (message: string) => void
}

/** Picks a portion of a product, starting from its default portion, and logs it for now. */
export function LogProduct({ productId, onLogged, onError }: Props) {
  const [product, setProduct] = useState<Product | null>(null)
  const [quantity, setQuantity] = useState('')
  const [unitId, setUnitId] = useState('')
  const [loadFailed, setLoadFailed] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    setProduct(null)
    setLoadFailed(false)
    Promise.all([api.product(productId), api.defaultPortion(productId)])
      .then(([nextProduct, portion]) => {
        if (active) {
          setProduct(nextProduct)
          setQuantity(String(portion.quantity))
          setUnitId(portion.unitId === null ? '' : String(portion.unitId))
        }
      })
      .catch(() => {
        if (active) {
          setLoadFailed(true)
        }
      })
    return () => {
      active = false
    }
  }, [productId])

  if (loadFailed) {
    return <p className="empty">The product could not be loaded. Scan it again to retry.</p>
  }
  if (!product) {
    return <p className="empty">Loading the product…</p>
  }

  async function log(event: FormEvent) {
    event.preventDefault()
    const amount = Number(quantity)
    if (!Number.isFinite(amount) || amount <= 0) {
      onError('Enter a quantity above 0')
      return
    }
    setSaving(true)
    try {
      await api.addEntry({ productId, quantity: amount, unitId: unitId ? Number(unitId) : null })
      onLogged()
    } catch (error) {
      onError(messageOf(error, 'Could not add the entry'))
      setSaving(false)
    }
  }

  const symbol = baseUnitSymbol(product.baseUnit)
  return (
    <form className="stack" onSubmit={log} aria-label={`Log ${product.name}`}>
      <div className="editor-portion">
        <label>
          Quantity
          <input type="number" inputMode="decimal" min="0.001" step="any" value={quantity}
            onChange={(event) => setQuantity(event.target.value)} required />
        </label>
        <label>
          Unit
          <select value={unitId} onChange={(event) => setUnitId(event.target.value)}>
            <option value="">{symbol}</option>
            {product.units.map((unit) => (
              <option key={unit.id} value={unit.id}>
                {unit.name} ({formatNumber(unit.amount)} {symbol})
              </option>
            ))}
          </select>
        </label>
      </div>
      <button type="submit" className="primary" disabled={saving}>Add to today</button>
    </form>
  )
}
