import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'
import type { DailySummary } from './api.ts'
import { CHEESE, CHEESE_ENTRY, SUMMARY, WATER, calls, mockApi } from './test-api.ts'

// SUMMARY is Monday 7 December, which is today in these tests.
const SUNDAY: DailySummary = { ...SUMMARY, date: '2026-12-06', entryCount: 1 }
const SUNDAY_ENTRY = { ...CHEESE_ENTRY, id: 8, consumedAt: '2026-12-06T18:00:00Z' }
const EMPTY_DAY: DailySummary = {
  ...SUMMARY,
  date: '2026-11-30',
  entryCount: 0,
  nutrients: SUMMARY.nutrients.map((line) => ({ ...line, consumed: 0 })),
}

const ROUTES = {
  'GET /api/summary/daily': SUMMARY,
  'GET /api/entries': [CHEESE_ENTRY],
  'GET /api/summary/daily?date=2026-12-06': SUNDAY,
  'GET /api/entries?date=2026-12-06': [SUNDAY_ENTRY],
  'GET /api/summary/daily?date=2026-11-30': EMPTY_DAY,
  'GET /api/entries?date=2026-11-30': [],
  'GET /api/products/water': WATER,
  'GET /api/products/12': CHEESE,
}

function openAt(hash: string) {
  window.history.replaceState(null, '', `/${hash}`)
}

beforeEach(() => {
  // Only the clock is fake, so Testing Library's waiting still works.
  vi.useFakeTimers({ toFake: ['Date'] })
  // 11:00 in Warsaw on Monday 7 December.
  vi.setSystemTime(new Date('2026-12-07T10:00:00Z'))
  openAt('')
})

afterEach(() => {
  openAt('')
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('Day history', () => {
  it('shows today with no way to go to a later day', async () => {
    mockApi(ROUTES)
    render(<App />)

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next day' })).toBeDisabled()
    expect(screen.queryByRole('button', { name: 'Today' })).not.toBeInTheDocument()
    const picker = screen.getByLabelText('Shown day')
    expect(picker).toHaveValue('2026-12-07')
    expect(picker).toHaveAttribute('max', '2026-12-07')
  })

  it('goes to the previous day and shows its progress and entries', async () => {
    const fetchMock = mockApi(ROUTES)
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Previous day' }))

    expect(await screen.findByText('Sunday 6 December')).toBeInTheDocument()
    expect(window.location.hash).toBe('#day=2026-12-06')
    expect(calls(fetchMock)).toContain('GET /api/summary/daily?date=2026-12-06')
    expect(calls(fetchMock)).toContain('GET /api/entries?date=2026-12-06')
    expect(screen.getByRole('heading', { name: 'Progress' })).toBeInTheDocument()
    // 18:00 UTC is 19:00 in Warsaw.
    expect(screen.getByText('19:00')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Edit Cheese' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next day' })).toBeEnabled()
    // Water is logged now, so quick-add is not offered on an earlier day.
    expect(screen.queryByRole('heading', { name: 'Water' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /\+ glass/ })).not.toBeInTheDocument()
  })

  it('returns to today with the Today button', async () => {
    openAt('#day=2026-12-06')
    mockApi(ROUTES)
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Today' }))

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    // The plain URL, without a bare '#'.
    expect(window.location.href).toBe(`${window.location.origin}/`)
    expect(screen.getByRole('button', { name: '+ glass (250 ml)' })).toBeInTheDocument()
  })

  it('ignores the partial years a desktop date field reports while a year is typed', async () => {
    const fetchMock = mockApi(ROUTES)
    render(<App />)
    const picker = await screen.findByLabelText('Shown day')

    for (const value of ['0002-11-30', '0020-11-30', '0202-11-30']) {
      fireEvent.change(picker, { target: { value } })
    }
    expect(window.location.hash).toBe('')
    expect(calls(fetchMock).some((call) => call.includes('?date=0'))).toBe(false)

    fireEvent.change(picker, { target: { value: '2026-11-30' } })
    expect(await screen.findByText('Nothing was logged on this day.')).toBeInTheDocument()
  })

  it('returns to today with the next-day button from yesterday', async () => {
    openAt('#day=2026-12-06')
    mockApi(ROUTES)
    render(<App />)

    await screen.findByText('Sunday 6 December')
    fireEvent.click(screen.getByRole('button', { name: 'Next day' }))

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    expect(window.location.hash).toBe('')
  })

  it('keeps the shown day on reload, from the URL', async () => {
    openAt('#day=2026-12-06')
    const fetchMock = mockApi(ROUTES)
    render(<App />)

    expect(await screen.findByText('Sunday 6 December')).toBeInTheDocument()
    expect(calls(fetchMock)).not.toContain('GET /api/summary/daily')
  })

  it('shows today for a later day in the URL', async () => {
    openAt('#day=2026-12-09')
    mockApi({ ...ROUTES, 'GET /api/summary/daily?date=2026-12-09': SUMMARY, 'GET /api/entries?date=2026-12-09': [] })
    render(<App />)

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    expect(window.location.hash).toBe('')
    expect(screen.getByText('Cheese')).toBeInTheDocument()
  })

  it('shows today for a day before the earliest one', async () => {
    openAt('#day=1999-06-01')
    const fetchMock = mockApi(ROUTES)
    render(<App />)

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    expect(calls(fetchMock).some((call) => call.includes('1999'))).toBe(false)
    expect(window.location.hash).toBe('')
  })

  it('shows today for a date that does not exist', async () => {
    openAt('#day=2026-02-30')
    const fetchMock = mockApi(ROUTES)
    render(<App />)

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    expect(calls(fetchMock).some((call) => call.includes('2026-02-30'))).toBe(false)
    expect(window.location.hash).toBe('')
  })

  it('stays on the add-item screen when a later day in the URL turns out to be today', async () => {
    openAt('#day=2026-12-09')
    let answerSummary: () => void = () => {}
    const summaryAnswered = new Promise<void>((resolve) => {
      answerSummary = resolve
    })
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path === '/api/summary/daily?date=2026-12-09') {
        await summaryAnswered
        return new Response(JSON.stringify(SUMMARY))
      }
      const routes: Record<string, unknown> = { ...ROUTES, 'GET /api/entries?date=2026-12-09': [] }
      return new Response(JSON.stringify(routes[`GET ${path}`] ?? null))
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    // The user opens the add-item screen before the first day has loaded.
    window.history.pushState(null, '', '/#add')
    window.dispatchEvent(new HashChangeEvent('hashchange'))
    answerSummary()

    expect(await screen.findByRole('heading', { name: 'Add item' })).toBeInTheDocument()
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/summary/daily', expect.anything()))
    expect(window.location.hash).toBe('#add')
    expect(screen.getByRole('heading', { name: 'Add item' })).toBeInTheDocument()
  })

  it('picks a day with the date picker and words an empty day', async () => {
    mockApi(ROUTES)
    render(<App />)

    fireEvent.change(await screen.findByLabelText('Shown day'), { target: { value: '2026-11-30' } })

    expect(await screen.findByText('Nothing was logged on this day.')).toBeInTheDocument()
    expect(window.location.hash).toBe('#day=2026-11-30')
    expect(screen.getByText('No calories from protein, carbohydrates or fat on this day.')).toBeInTheDocument()
  })

  it('reloads the shown earlier day, not today, when the app comes back to the foreground', async () => {
    openAt('#day=2026-12-06')
    const fetchMock = mockApi(ROUTES)
    render(<App />)
    await screen.findByText('Sunday 6 December')

    document.dispatchEvent(new Event('visibilitychange'))

    await waitFor(() =>
      expect(calls(fetchMock).filter((call) => call === 'GET /api/summary/daily?date=2026-12-06')).toHaveLength(2),
    )
    expect(calls(fetchMock)).not.toContain('GET /api/summary/daily')
  })

  it('reloads the earlier day after deleting one of its entries', async () => {
    openAt('#day=2026-12-06')
    const fetchMock = mockApi({ ...ROUTES, 'DELETE /api/entries/8': () => ({ status: 204 }) })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    render(<App />)

    const entries = await screen.findByRole('region', { name: /Entries/ })
    fireEvent.click(within(entries).getByRole('button', { name: 'Delete Cheese' }))

    await waitFor(() =>
      expect(calls(fetchMock).filter((call) => call === 'GET /api/entries?date=2026-12-06')).toHaveLength(2),
    )
    expect(calls(fetchMock)).toContain('DELETE /api/entries/8')
  })

  it('shows today after saving on another screen opened from an earlier day', async () => {
    openAt('#day=2026-12-06')
    mockApi({ ...ROUTES, 'GET /api/targets/daily': [{ nutrient: 'PROTEIN', min: 120, max: null }] })
    render(<App />)
    await screen.findByText('Sunday 6 December')

    window.history.pushState(null, '', '/#targets')
    window.dispatchEvent(new HashChangeEvent('hashchange'))
    fireEvent.click(await screen.findByRole('button', { name: 'Save targets' }))

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
    expect(screen.getByText('Monday 7 December')).toBeInTheDocument()
    expect(window.location.hash).toBe('')
  })

  it('goes back to the day before with the browser history', async () => {
    mockApi(ROUTES)
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Previous day' }))
    await screen.findByText('Sunday 6 December')
    window.history.back()

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
  })
})
