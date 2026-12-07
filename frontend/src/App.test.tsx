import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'
import { CHEESE, CHEESE_ENTRY, SUMMARY, WATER, calls, mockApi } from './test-api.ts'

const BASE_ROUTES = {
  'GET /api/summary/daily': SUMMARY,
  'GET /api/entries': [CHEESE_ENTRY],
  'GET /api/products/water': WATER,
  'GET /api/products/12': CHEESE,
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('Dashboard', () => {
  it("shows today's progress, the macro split and the entries", async () => {
    mockApi(BASE_ROUTES)
    render(<App />)

    const protein = await screen.findByRole('progressbar', { name: 'Protein' })
    expect(protein).toHaveAttribute('aria-valuenow', '100')
    expect(protein).toHaveAttribute('aria-valuemax', '120')
    expect(screen.getByText('min 120 g')).toBeInTheDocument()
    expect(screen.getByText('1,800 to 2,200 kcal')).toBeInTheDocument()
    expect(screen.getByText('Above limit')).toBeInTheDocument()
    expect(screen.getByText('2 entries have no water value, so the total may be low.')).toBeInTheDocument()

    // 100 g protein = 400 kcal, 150 g carbohydrates = 600 kcal, 50 g fat = 450 kcal.
    const legend = screen.getByRole('list', { name: 'Calories by macronutrient' })
    expect(within(legend).getByText('28% (400 kcal)')).toBeInTheDocument()
    expect(within(legend).getByText('41% (600 kcal)')).toBeInTheDocument()
    expect(within(legend).getByText('31% (450 kcal)')).toBeInTheDocument()

    // 07:30 UTC is 08:30 in the configured zone (Europe/Warsaw), whatever the browser's zone.
    expect(screen.getByText('08:30')).toBeInTheDocument()
    expect(screen.getByText('Monday 7 December')).toBeInTheDocument()
    expect(screen.getByText('Cheese')).toBeInTheDocument()
    expect(screen.getByText('2 slice (40 g)')).toBeInTheDocument()
    expect(screen.getByText('140 kcal')).toBeInTheDocument()
  })

  it('adds a glass of water and reloads', async () => {
    const posted: unknown[] = []
    const fetchMock = mockApi({
      ...BASE_ROUTES,
      'POST /api/entries': (body: unknown) => {
        posted.push(body)
        return { status: 201, body: CHEESE_ENTRY }
      },
    })
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: '+ glass (250 ml)' }))

    await waitFor(() => expect(posted).toEqual([{ productId: 1, unitId: 2 }]))
    await waitFor(() =>
      expect(calls(fetchMock).filter((call) => call === 'GET /api/summary/daily')).toHaveLength(2),
    )
  })

  it('deletes an entry after confirmation', async () => {
    const fetchMock = mockApi({ ...BASE_ROUTES, 'DELETE /api/entries/7': () => ({ status: 204 }) })
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true)
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Delete Cheese' }))

    expect(confirm).toHaveBeenCalledWith('Delete Cheese (2 slice (40 g))?')
    await waitFor(() => expect(calls(fetchMock)).toContain('DELETE /api/entries/7'))
  })

  it('does not delete when the confirmation is cancelled', async () => {
    const fetchMock = mockApi(BASE_ROUTES)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Delete Cheese' }))

    expect(calls(fetchMock)).not.toContain('DELETE /api/entries/7')
  })

  it('edits the time and portion of an entry and keeps its meal label', async () => {
    const updates: unknown[] = []
    mockApi({
      ...BASE_ROUTES,
      'PUT /api/entries/7': (body: unknown) => {
        updates.push(body)
        return { body: CHEESE_ENTRY }
      },
    })
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Edit Cheese' }))
    const form = screen.getByRole('form', { name: 'Edit Cheese' })
    await within(form).findByRole('option', { name: 'block (200 g)' })
    fireEvent.change(within(form).getByLabelText('Quantity'), { target: { value: '1' } })
    fireEvent.change(within(form).getByLabelText('Unit'), { target: { value: '32' } })
    fireEvent.change(within(form).getByLabelText('Time'), { target: { value: '2026-12-07T09:15' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(updates).toHaveLength(1))
    expect(updates[0]).toEqual({
      // 09:15 in Warsaw (UTC+1 in December).
      consumedAt: '2026-12-07T08:15:00.000Z',
      quantity: 1,
      unitId: 32,
      mealLabel: 'breakfast',
    })
    await waitFor(() => expect(screen.queryByRole('form', { name: 'Edit Cheese' })).not.toBeInTheDocument())
  })

  it('shows the reason when the backend refuses a change', async () => {
    mockApi({
      ...BASE_ROUTES,
      'PUT /api/entries/7': () => ({ status: 400, body: { message: 'quantity must be at least 0.001' } }),
    })
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Edit Cheese' }))
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('quantity must be at least 0.001')
  })

  it('shows an error when today cannot be loaded', async () => {
    mockApi({ ...BASE_ROUTES, 'GET /api/summary/daily': () => ({ status: 500, body: {} }) })
    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Request failed (HTTP 500)')
  })

  it('keeps the exact time when only the portion is edited', async () => {
    const updates: { consumedAt: string }[] = []
    mockApi({
      ...BASE_ROUTES,
      // In the hour that repeats when summer time ends, with seconds.
      'GET /api/entries': [{ ...CHEESE_ENTRY, consumedAt: '2026-10-25T00:30:15Z' }],
      'PUT /api/entries/7': (body: unknown) => {
        updates.push(body as { consumedAt: string })
        return { body: CHEESE_ENTRY }
      },
    })
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Edit Cheese' }))
    fireEvent.change(screen.getByLabelText('Quantity'), { target: { value: '3' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(updates).toHaveLength(1))
    expect(updates[0].consumedAt).toBe('2026-10-25T00:30:15Z')
  })

  it('opens the editor with the time in the configured zone', async () => {
    mockApi(BASE_ROUTES)
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Edit Cheese' }))

    expect(screen.getByLabelText('Time')).toHaveValue('2026-12-07T08:30')
  })

  it('retries when the first load failed and the error is dismissed', async () => {
    let summaryCalls = 0
    mockApi({
      ...BASE_ROUTES,
      'GET /api/summary/daily': () => {
        summaryCalls++
        return summaryCalls === 1 ? { status: 503, body: { message: 'Database is starting' } } : { body: SUMMARY }
      },
    })
    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Database is starting')
    fireEvent.click(screen.getByRole('button', { name: 'Dismiss and retry' }))

    expect(await screen.findByRole('progressbar', { name: 'Protein' })).toBeInTheDocument()
  })

  it('says so when the water product cannot be loaded', async () => {
    mockApi({ ...BASE_ROUTES, 'GET /api/products/water': () => ({ status: 500 }) })
    render(<App />)

    expect(await screen.findByText('Water quick-add is not available right now.')).toBeInTheDocument()
  })

  it('shows empty states on a day without entries', async () => {
    mockApi({
      ...BASE_ROUTES,
      'GET /api/summary/daily': { ...SUMMARY, entryCount: 0, nutrients: SUMMARY.nutrients.map((line) => ({ ...line, consumed: 0 })) },
      'GET /api/entries': [],
    })
    render(<App />)

    expect(await screen.findByText('Nothing logged yet today.')).toBeInTheDocument()
    expect(screen.getByText('No calories from protein, carbohydrates or fat yet today.')).toBeInTheDocument()
  })
})
