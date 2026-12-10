import { useEffect, useState, type FormEvent } from 'react'
import { api, messageOf, type Entry, type Unit } from '../api.ts'
import { baseUnitSymbol, formatNumber, formatPortion, formatTime, fromLocalInput, toLocalInput } from '../format.ts'

interface Props {
  entries: Entry[]
  /** The configured zone that times are shown and edited in. */
  zone: string
  onChanged: () => void
  onError: (message: string) => void
  /** False for an earlier day, which changes the empty-list wording. */
  isToday?: boolean
}

export function EntryList({ entries, zone, onChanged, onError, isToday = true }: Props) {
  const [editingId, setEditingId] = useState<number | null>(null)
  const [busyId, setBusyId] = useState<number | null>(null)

  if (entries.length === 0) {
    return <p className="empty">{isToday ? 'Nothing logged yet today.' : 'Nothing was logged on this day.'}</p>
  }

  async function remove(entry: Entry) {
    if (!window.confirm(`Delete ${entry.product.name} (${formatPortion(entry)})?`)) {
      return
    }
    setBusyId(entry.id)
    try {
      await api.deleteEntry(entry.id)
      onChanged()
    } catch (error) {
      onError(messageOf(error, 'Could not delete the entry'))
    } finally {
      setBusyId(null)
    }
  }

  return (
    <ul className="entry-list">
      {entries.map((entry) =>
        editingId === entry.id ? (
          <li key={entry.id} className="entry editing">
            <EntryEditor
              entry={entry}
              zone={zone}
              onCancel={() => setEditingId(null)}
              onSaved={() => {
                setEditingId(null)
                onChanged()
              }}
              onError={onError}
            />
          </li>
        ) : (
          <li key={entry.id} className="entry">
            <time dateTime={entry.consumedAt}>{formatTime(entry.consumedAt, zone)}</time>
            <div className="entry-main">
              <a className="entry-name" href={`#product=${entry.product.id}`}
                title={`Edit the product ${entry.product.name}`}>
                {entry.product.name}
              </a>
              <span className="entry-portion">{formatPortion(entry)}</span>
            </div>
            <span className="entry-kcal">
              {entry.nutrients.calories === null ? '? kcal' : `${formatNumber(entry.nutrients.calories, 0)} kcal`}
            </span>
            <div className="entry-actions">
              <button type="button" onClick={() => setEditingId(entry.id)} disabled={busyId === entry.id}
                aria-label={`Edit ${entry.product.name}`}>
                Edit
              </button>
              <button type="button" className="danger" onClick={() => remove(entry)} disabled={busyId === entry.id}
                aria-label={`Delete ${entry.product.name}`}>
                Delete
              </button>
            </div>
          </li>
        ),
      )}
    </ul>
  )
}

interface EditorProps {
  entry: Entry
  zone: string
  onCancel: () => void
  onSaved: () => void
  onError: (message: string) => void
}

/** Edits the time and portion of an entry. The meal label is kept as it is. */
function EntryEditor({ entry, zone, onCancel, onSaved, onError }: EditorProps) {
  const initialTime = toLocalInput(entry.consumedAt, zone)
  const [time, setTime] = useState(initialTime)
  const [quantity, setQuantity] = useState(String(entry.quantity))
  const [unitId, setUnitId] = useState<string>(entry.unit ? String(entry.unit.id) : '')
  const [units, setUnits] = useState<Unit[]>(entry.unit ? [entry.unit] : [])
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    api.product(entry.product.id)
      .then((product) => {
        if (active) {
          setUnits(product.units)
        }
      })
      .catch(() => {
        // Keep the entry's own unit. Changing it is then not offered.
      })
    return () => {
      active = false
    }
  }, [entry.product.id])

  async function save(event: FormEvent) {
    event.preventDefault()
    const amount = Number(quantity)
    if (!time || !Number.isFinite(amount) || amount <= 0) {
      onError('Enter a time and a quantity above 0')
      return
    }
    setSaving(true)
    try {
      await api.updateEntry(entry.id, {
        // An unchanged time keeps the exact instant (its seconds, and the right one of a repeated hour).
        consumedAt: time === initialTime ? entry.consumedAt : fromLocalInput(time, zone),
        quantity: amount,
        unitId: unitId ? Number(unitId) : null,
        mealLabel: entry.mealLabel,
      })
      onSaved()
    } catch (error) {
      onError(messageOf(error, 'Could not save the entry'))
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="entry-editor" onSubmit={save} aria-label={`Edit ${entry.product.name}`}>
      <strong>{entry.product.name}</strong>
      <label>
        Time
        <input type="datetime-local" value={time} onChange={(event) => setTime(event.target.value)} required />
      </label>
      <div className="editor-portion">
        <label>
          Quantity
          <input type="number" inputMode="decimal" min="0.001" step="any" value={quantity}
            onChange={(event) => setQuantity(event.target.value)} required />
        </label>
        <label>
          Unit
          <select value={unitId} onChange={(event) => setUnitId(event.target.value)}>
            <option value="">{baseUnitSymbol(entry.product.baseUnit)}</option>
            {units.map((unit) => (
              <option key={unit.id} value={unit.id}>
                {unit.name} ({formatNumber(unit.amount)} {baseUnitSymbol(entry.product.baseUnit)})
              </option>
            ))}
          </select>
        </label>
      </div>
      <div className="entry-actions">
        <button type="submit" className="primary" disabled={saving}>Save</button>
        <button type="button" onClick={onCancel} disabled={saving}>Cancel</button>
      </div>
    </form>
  )
}
