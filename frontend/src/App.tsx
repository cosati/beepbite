import { useCallback, useEffect, useRef, useState } from 'react'
import { api, messageOf, type DailySummary, type Entry, type Product } from './api.ts'
import { AddItem } from './components/AddItem.tsx'
import { DayNav, FIRST_DAY } from './components/DayNav.tsx'
import { EntryList } from './components/EntryList.tsx'
import { MacroDonut } from './components/MacroDonut.tsx'
import { ProgressBars } from './components/ProgressBars.tsx'
import { TargetsForm } from './components/TargetsForm.tsx'
import { WaterQuickAdd } from './components/WaterQuickAdd.tsx'
import { formatDay, isCalendarDate, todayIn } from './format.ts'

type View = 'dashboard' | 'add' | 'targets'

const TITLES: Record<View, string> = { dashboard: 'BeepBite', add: 'Add item', targets: 'Daily targets' }

interface Route {
  view: View
  /** The day the dashboard shows (YYYY-MM-DD), null for today. */
  day: string | null
}

/**
 * The screen named by the URL hash, so the browser's back button and a reload keep it:
 * `#add`, `#targets`, `#day=2026-12-07` for an earlier day, anything else for today.
 */
function routeOfHash(): Route {
  const hash = window.location.hash
  if (hash === '#add') {
    return { view: 'add', day: null }
  }
  if (hash === '#targets') {
    return { view: 'targets', day: null }
  }
  const day = hash.startsWith('#day=') ? hash.slice('#day='.length) : null
  return { view: 'dashboard', day: day && isCalendarDate(day) && day >= FIRST_DAY ? day : null }
}

/** Drops the hash, so the URL shows today. */
function clearHash() {
  window.history.replaceState(null, '', window.location.pathname + window.location.search)
}

/**
 * The dashboard of one day (progress against targets, calories by macro, entries, and water
 * quick-add for today), the add-item screen at `#add` and the daily targets at `#targets`.
 */
function App() {
  const [route, setRoute] = useState<Route>(routeOfHash)
  const [summary, setSummary] = useState<DailySummary | null>(null)
  const [entries, setEntries] = useState<Entry[]>([])
  const [water, setWater] = useState<Product | null>(null)
  const [error, setError] = useState<string | null>(null)
  // The configured zone, from the first summary. Needed to know which day is today.
  const [zone, setZone] = useState<string | null>(null)
  // The shown day for loads started from event handlers, which do not see the latest state.
  const shownDay = useRef<string | null>(route.day)
  // Only the latest load may update the screen, so a slow older answer cannot overwrite a newer one.
  const latestLoad = useRef(0)

  const load = useCallback(async function loadDay(): Promise<void> {
    const loadNumber = ++latestLoad.current
    const day = shownDay.current
    try {
      const [nextSummary, nextEntries] = await Promise.all([api.dailySummary(day), api.entries(day)])
      if (loadNumber !== latestLoad.current) {
        return
      }
      if (day !== null && day >= todayIn(nextSummary.timezone)) {
        // Today or a later day in the URL: show today, which follows the date when it changes.
        shownDay.current = null
        // Only touch the URL while the dashboard is open, not after a switch to another screen.
        if (routeOfHash().view === 'dashboard') {
          clearHash()
          setRoute({ view: 'dashboard', day: null })
        }
        return loadDay()
      }
      setZone(nextSummary.timezone)
      setSummary(nextSummary)
      setEntries(nextEntries)
      setError(null)
    } catch (caught) {
      if (loadNumber === latestLoad.current) {
        setError(messageOf(caught, 'Could not load the day'))
      }
    }
  }, [])

  useEffect(() => {
    if (window.location.hash.startsWith('#day=') && routeOfHash().day === null) {
      // A date that does not exist, such as 2026-02-30: today is shown, so the URL says so.
      clearHash()
    }
    load()
    api.water().then(setWater).catch(() => setWater(null))
    // Reload when the app comes back to the foreground. When today is shown, this moves on to the
    // new date the next morning. An earlier day stays shown.
    const onVisible = () => {
      if (document.visibilityState === 'visible') {
        load()
      }
    }
    document.addEventListener('visibilitychange', onVisible)
    // Another day, or back on the dashboard after adding an item.
    const onHashChange = () => {
      const next = routeOfHash()
      if (next.view === 'dashboard' && next.day !== shownDay.current) {
        shownDay.current = next.day
        // Do not show the previous day's figures under the new date.
        setSummary(null)
        setEntries([])
      }
      setRoute(next)
      if (next.view === 'dashboard') {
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

  /** After logging an item or saving targets: show today with the change. */
  function backToDashboard() {
    // Replace the screen's history entry, so Back afterwards does not reopen it.
    clearHash()
    if (shownDay.current !== null) {
      shownDay.current = null
      setSummary(null)
      setEntries([])
    }
    setRoute({ view: 'dashboard', day: null })
    load()
  }

  /** Shows another day. Each day is a history entry, so Back returns to the day before. */
  function showDay(day: string) {
    const today = zone ? todayIn(zone) : null
    if (today !== null && day >= today) {
      if (window.location.hash !== '') {
        // Setting the hash to '' would leave a bare '#'. Push the plain URL and announce it instead.
        window.history.pushState(null, '', window.location.pathname + window.location.search)
        window.dispatchEvent(new HashChangeEvent('hashchange'))
      }
      return
    }
    window.location.hash = `day=${day}`
  }

  function dismissError() {
    setError(null)
    if (!summary) {
      // Nothing is shown yet, so try loading again instead of waiting forever.
      load()
    }
  }

  const isToday = route.day === null
  const today = zone ? todayIn(zone) : null

  return (
    <main>
      <header className="page-head">
        <div>
          <p className="eyebrow">
            {summary ? formatDay(summary.date) : route.day ? formatDay(route.day) : 'Today'}
          </p>
          <h1>{TITLES[route.view]}</h1>
        </div>
        {route.view === 'dashboard' ? (
          <nav className="head-actions">
            <a className="button" href="#targets">Targets</a>
            <a className="button primary" href="#add">+ Add item</a>
          </nav>
        ) : (
          <a className="button" href="#">Back to today</a>
        )}
      </header>

      {route.view === 'add' && <AddItem onLogged={backToDashboard} />}

      {route.view === 'targets' && <TargetsForm onSaved={backToDashboard} />}

      {route.view === 'dashboard' && today && (
        <DayNav day={route.day ?? today} today={today} onChange={showDay} />
      )}

      {route.view === 'dashboard' && error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={dismissError} aria-label={summary ? 'Dismiss' : 'Dismiss and retry'}>
            ×
          </button>
        </div>
      )}

      {route.view === 'dashboard' && !summary && !error && <p className="empty">Loading…</p>}

      {route.view === 'dashboard' && summary && (
        <div className="dashboard">
          <section className="card" aria-labelledby="progress-title">
            <h2 id="progress-title">{isToday ? "Today's progress" : 'Progress'}</h2>
            <ProgressBars nutrients={summary.nutrients} />
          </section>

          {isToday && (
            <section className="card" aria-labelledby="water-title">
              <h2 id="water-title">Water</h2>
              <WaterQuickAdd water={water} onAdded={load} onError={setError} />
            </section>
          )}

          <section className="card" aria-labelledby="macros-title">
            <h2 id="macros-title">Calories by macro</h2>
            <MacroDonut nutrients={summary.nutrients} isToday={isToday} />
          </section>

          <section className="card entries-card" aria-labelledby="entries-title">
            <h2 id="entries-title">
              Entries <span className="count">{summary.entryCount}</span>
            </h2>
            <EntryList entries={entries} zone={summary.timezone} onChanged={load} onError={setError}
              isToday={isToday} />
          </section>
        </div>
      )}
    </main>
  )
}

export default App
