import { useEffect, useRef, useState, type FormEvent } from 'react'
import { api, messageOf, type Nutrient, type Target } from '../api.ts'
import { DASHBOARD_NUTRIENTS, NUTRIENT_LABELS, nutrientUnit } from '../format.ts'

interface Props {
  /** Every changed target was saved. */
  onSaved: () => void
}

interface Bounds {
  min: string
  max: string
}

function toField(value: number | null): string {
  return value === null ? '' : String(value)
}

/** Empty is null. Anything else must be a number of at least 0. */
function parseBound(value: string): number | null | undefined {
  if (value.trim() === '') {
    return null
  }
  const number = Number(value)
  return Number.isFinite(number) && number >= 0 ? number : undefined
}

/**
 * The daily targets: an optional min and max per nutrient. Saving sends only the changed
 * nutrients, one `PUT /api/targets/daily/{nutrient}` each. The backend checks the ranges.
 */
export function TargetsForm({ onSaved }: Props) {
  // The targets as the backend has them, to find what changed.
  const [saved, setSaved] = useState<Target[] | null>(null)
  const [fields, setFields] = useState<Partial<Record<Nutrient, Bounds>>>({})
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  // False after leaving the screen, so late answers change nothing.
  const mounted = useRef(true)

  function load() {
    setError(null)
    api
      .dailyTargets()
      .then((targets) => {
        if (mounted.current) {
          setSaved(targets)
          setFields(Object.fromEntries(targets.map((t) => [t.nutrient, { min: toField(t.min), max: toField(t.max) }])))
        }
      })
      .catch((caught) => mounted.current && setError(messageOf(caught, 'Could not load the targets')))
  }

  useEffect(() => {
    mounted.current = true
    load()
    return () => {
      mounted.current = false
    }
  }, [])

  function change(nutrient: Nutrient, bound: keyof Bounds, value: string) {
    setFields((current) => ({ ...current, [nutrient]: { ...current[nutrient]!, [bound]: value } }))
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (!saved) {
      return
    }
    // A number field reports text it cannot read (such as "1,5" in some browsers) as empty.
    // Refuse it, instead of saving it as "no limit".
    const unreadable = [...(event.currentTarget as HTMLFormElement).querySelectorAll('input')].some(
      (input) => input.validity.badInput,
    )
    if (unreadable) {
      setError('A field holds text that is not a number. Use a dot for decimals, such as 2.5')
      return
    }
    const changes: Target[] = []
    for (const target of saved) {
      const label = NUTRIENT_LABELS[target.nutrient]
      const bounds = fields[target.nutrient]!
      const min = parseBound(bounds.min)
      const max = parseBound(bounds.max)
      if (min === undefined || max === undefined) {
        setError(`${label}: enter a number of at least 0, or leave the field empty`)
        return
      }
      if (min !== null && max !== null && min > max) {
        setError(`${label}: the min must not be above the max`)
        return
      }
      if (min !== target.min || max !== target.max) {
        changes.push({ nutrient: target.nutrient, min, max })
      }
    }

    setSaving(true)
    setError(null)
    let current = saved
    for (const change of changes) {
      let answer: Target
      try {
        answer = await api.setDailyTarget(change.nutrient, change.min, change.max)
      } catch (caught) {
        if (mounted.current) {
          setError(`${NUTRIENT_LABELS[change.nutrient]}: ${messageOf(caught, 'could not save the target')}`)
          setSaving(false)
        }
        return
      }
      if (!mounted.current) {
        return
      }
      // Keep what was saved, as the backend rounded it (2 decimals), so a retry after a later
      // failure sends only the rest.
      current = current.map((target) => (target.nutrient === answer.nutrient ? answer : target))
      setSaved(current)
      setFields((fieldsNow) => ({ ...fieldsNow, [answer.nutrient]: { min: toField(answer.min), max: toField(answer.max) } }))
    }
    setSaving(false)
    onSaved()
  }

  if (!saved) {
    return error ? (
      <div className="banner error" role="alert">
        <span>{error}</span>
        <button type="button" onClick={load} aria-label="Retry">↻</button>
      </div>
    ) : (
      <p className="empty">Loading targets…</p>
    )
  }

  return (
    <form className="card stack" onSubmit={save} aria-label="Daily targets">
      <p className="empty">Leave a field empty for no limit. Clear both to remove the target.</p>
      {error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={() => setError(null)} aria-label="Dismiss">×</button>
        </div>
      )}
      {saved.map(({ nutrient }) => {
        const unit = nutrientUnit(nutrient)
        const bounds = fields[nutrient]!
        return (
          <fieldset key={nutrient} className="target-row">
            <legend>
              {NUTRIENT_LABELS[nutrient]} ({unit})
            </legend>
            {!DASHBOARD_NUTRIENTS.includes(nutrient) && (
              <p className="empty target-note">Not shown on the dashboard yet.</p>
            )}
            <div className="field-grid">
              <label>
                Min
                <input type="number" inputMode="decimal" min="0" step="any" value={bounds.min}
                  onChange={(event) => change(nutrient, 'min', event.target.value)} />
              </label>
              <label>
                Max
                <input type="number" inputMode="decimal" min="0" step="any" value={bounds.max}
                  onChange={(event) => change(nutrient, 'max', event.target.value)} />
              </label>
            </div>
          </fieldset>
        )
      })}
      <button type="submit" className="primary" disabled={saving}>
        {saving ? 'Saving…' : 'Save targets'}
      </button>
    </form>
  )
}
