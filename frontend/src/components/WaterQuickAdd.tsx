import { useState } from 'react'
import { api, messageOf, type Product } from '../api.ts'
import { baseUnitSymbol, formatNumber } from '../format.ts'

interface Props {
  /** The built-in water product, null while it loads or when it could not be loaded. */
  water: Product | null
  onAdded: () => void
  onError: (message: string) => void
}

/** One button per unit of the built-in water product, such as "+ glass (250 ml)". */
export function WaterQuickAdd({ water, onAdded, onError }: Props) {
  const [busy, setBusy] = useState(false)

  if (!water) {
    return <p className="empty">Water quick-add is not available right now.</p>
  }

  async function add(productId: number, unitId: number) {
    setBusy(true)
    try {
      await api.addEntry({ productId, unitId })
      onAdded()
    } catch (error) {
      onError(messageOf(error, 'Could not add water'))
    } finally {
      setBusy(false)
    }
  }

  const symbol = baseUnitSymbol(water.baseUnit)
  return (
    <div className="water-buttons">
      {water.units.map((unit) => (
        <button key={unit.id} type="button" disabled={busy} onClick={() => add(water.id, unit.id)}>
          + {unit.name} ({formatNumber(unit.amount, 0)} {symbol})
        </button>
      ))}
    </div>
  )
}
