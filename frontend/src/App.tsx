import { useCallback, useEffect, useState } from 'react'
import { api, type DailySummary, type Entry, type Product } from './api.ts'
import { EntryList } from './components/EntryList.tsx'
import { MacroDonut } from './components/MacroDonut.tsx'
import { ProgressBars } from './components/ProgressBars.tsx'
import { WaterQuickAdd } from './components/WaterQuickAdd.tsx'

function formatDay(date: string): string {
  // Noon avoids a date shift in any zone.
  return new Date(`${date}T12:00:00`).toLocaleDateString('en-GB', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  })
}

/** Today's dashboard: progress against targets, calories by macro, entries and water quick-add. */
function App() {
  const [summary, setSummary] = useState<DailySummary | null>(null)
  const [entries, setEntries] = useState<Entry[]>([])
  const [water, setWater] = useState<Product | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    try {
      const [nextSummary, nextEntries] = await Promise.all([api.dailySummary(), api.todaysEntries()])
      setSummary(nextSummary)
      setEntries(nextEntries)
      setError(null)
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load today')
    }
  }, [])

  useEffect(() => {
    load()
    api.water().then(setWater).catch(() => setWater(null))
    // Reload when the app comes back to the foreground, for example the next morning.
    const onVisible = () => {
      if (document.visibilityState === 'visible') {
        load()
      }
    }
    document.addEventListener('visibilitychange', onVisible)
    return () => document.removeEventListener('visibilitychange', onVisible)
  }, [load])

  return (
    <main>
      <header className="page-head">
        <p className="eyebrow">{summary ? formatDay(summary.date) : 'Today'}</p>
        <h1>BeepBite</h1>
      </header>

      {error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={() => setError(null)} aria-label="Dismiss">
            ×
          </button>
        </div>
      )}

      {!summary && !error && <p className="empty">Loading today…</p>}

      {summary && (
        <div className="dashboard">
          <section className="card" aria-labelledby="progress-title">
            <h2 id="progress-title">Today's progress</h2>
            <ProgressBars nutrients={summary.nutrients} />
          </section>

          <section className="card" aria-labelledby="water-title">
            <h2 id="water-title">Water</h2>
            <WaterQuickAdd water={water} onAdded={load} onError={setError} />
          </section>

          <section className="card" aria-labelledby="macros-title">
            <h2 id="macros-title">Calories by macro</h2>
            <MacroDonut nutrients={summary.nutrients} />
          </section>

          <section className="card entries-card" aria-labelledby="entries-title">
            <h2 id="entries-title">
              Entries <span className="count">{summary.entryCount}</span>
            </h2>
            <EntryList entries={entries} onChanged={load} onError={setError} />
          </section>
        </div>
      )}
    </main>
  )
}

export default App
