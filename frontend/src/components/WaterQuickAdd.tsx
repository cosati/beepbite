import { useState } from 'react'
import { api, type Product } from '../api.ts'
import { formatNumber } from '../format.ts'

interface Props {
  water: Product | null
  onAdded: () => void
  onError: (message: string) => void
}

/** One button per unit of the built-in water product, such as "+ glass (250 ml)". */
export function WaterQuickAdd({ water, onAdded, onError }: Props) {
  const [busy, setBusy] = useState(false)

  if (!water) {
    return null
  }

  async function add(unitId: number) {
    setBusy(true)
    try {
      await api.addEntry(water!.id, unitId)
      onAdded()
    } catch (error) {
      onError(error instanceof Error ? error.message : 'Could not add water')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="water-buttons">
      {water.units.map((unit) => (
        <button key={unit.id} type="button" disabled={busy} onClick={() => add(unit.id)}>
          + {unit.name} ({formatNumber(unit.amount, 0)} ml)
        </button>
      ))}
    </div>
  )
}
