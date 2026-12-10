import { useCallback, useEffect, useRef, useState } from 'react'
import { api, messageOf, type DailySummary, type Entry, type Product } from './api.ts'
import { AddItem } from './components/AddItem.tsx'
import { EntryList } from './components/EntryList.tsx'
import { MacroDonut } from './components/MacroDonut.tsx'
import { ProgressBars } from './components/ProgressBars.tsx'
import { TargetsForm } from './components/TargetsForm.tsx'
import { WaterQuickAdd } from './components/WaterQuickAdd.tsx'
import { formatDay } from './format.ts'

type View = 'dashboard' | 'add' | 'targets'

const TITLES: Record<View, string> = { dashboard: 'BeepBite', add: 'Add item', targets: 'Daily targets' }

/** The screen named by the URL hash, so the browser's back button returns to the dashboard. */
function viewOfHash(): View {
  switch (window.location.hash) {
    case '#add':
      return 'add'
    case '#targets':
      return 'targets'
    default:
      return 'dashboard'
  }
}

/**
 * Today's dashboard (progress against targets, calories by macro, entries and water quick-add),
 * the add-item screen at `#add` and the daily targets at `#targets`.
 */
function App() {
  const [view, setView] = useState<View>(viewOfHash)
  const [summary, setSummary] = useState<DailySummary | null>(null)
  const [entries, setEntries] = useState<Entry[]>([])
  const [water, setWater] = useState<Product | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Only the latest load may update the screen, so a slow older answer cannot overwrite a newer one.
  const latestLoad = useRef(0)

  const load = useCallback(async () => {
    const loadNumber = ++latestLoad.current
    try {
      const [nextSummary, nextEntries] = await Promise.all([api.dailySummary(), api.todaysEntries()])
      if (loadNumber === latestLoad.current) {
        setSummary(nextSummary)
        setEntries(nextEntries)
        setError(null)
      }
    } catch (caught) {
      if (loadNumber === latestLoad.current) {
        setError(messageOf(caught, 'Could not load today'))
      }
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
    // Back on the dashboard after adding an item: show the new entry.
    const onHashChange = () => {
      const next = viewOfHash()
      setView(next)
      if (next === 'dashboard') {
        load()
      }
    }
    window.addEventListener('hashchange', onHashChange)
    return () => {
      document.removeEventListener('visibilitychange', onVisible)
      window.removeEventListener('hashchange', onHashChange)
      // Ignore answers that arrive after unmounting.
      latestLoad.current++
    }
  }, [load])

  /** After logging an item or saving targets: show the dashboard with the change. */
  function backToDashboard() {
    // Replace the screen's history entry, so Back afterwards does not reopen it.
    window.history.replaceState(null, '', window.location.pathname + window.location.search)
    setView('dashboard')
    load()
  }

  function dismissError() {
    setError(null)
    if (!summary) {
      // Nothing is shown yet, so try loading again instead of waiting forever.
      load()
    }
  }

  return (
    <main>
      <header className="page-head">
        <div>
          <p className="eyebrow">{summary ? formatDay(summary.date) : 'Today'}</p>
          <h1>{TITLES[view]}</h1>
        </div>
        {view === 'dashboard' ? (
          <nav className="head-actions">
            <a className="button" href="#targets">Targets</a>
            <a className="button primary" href="#add">+ Add item</a>
          </nav>
        ) : (
          <a className="button" href="#">Back to today</a>
        )}
      </header>

      {view === 'add' && <AddItem onLogged={backToDashboard} />}

      {view === 'targets' && <TargetsForm onSaved={backToDashboard} />}

      {view === 'dashboard' && error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={dismissError} aria-label={summary ? 'Dismiss' : 'Dismiss and retry'}>
            ×
          </button>
        </div>
      )}

      {view === 'dashboard' && !summary && !error && <p className="empty">Loading today…</p>}

      {view === 'dashboard' && summary && (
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
            <EntryList entries={entries} zone={summary.timezone} onChanged={load} onError={setError} />
          </section>
        </div>
      )}
    </main>
  )
}

export default App
