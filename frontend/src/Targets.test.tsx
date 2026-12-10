import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'
import type { Target } from './api.ts'
import { CHEESE_ENTRY, SUMMARY, WATER, calls, mockApi } from './test-api.ts'

const TARGETS: Target[] = [
  { nutrient: 'CALORIES', min: 1800, max: 2200 },
  { nutrient: 'PROTEIN', min: 120, max: null },
  { nutrient: 'FAT', min: null, max: null },
  { nutrient: 'CARBOHYDRATES', min: null, max: null },
  { nutrient: 'SALT', min: null, max: 5 },
  { nutrient: 'WATER', min: 2000, max: null },
  { nutrient: 'SUGARS', min: null, max: null },
  { nutrient: 'SATURATED_FAT', min: null, max: null },
  { nutrient: 'FIBER', min: null, max: null },
]

const BASE_ROUTES = {
  'GET /api/summary/daily': SUMMARY,
  'GET /api/entries': [CHEESE_ENTRY],
  'GET /api/products/water': WATER,
  'GET /api/targets/daily': TARGETS,
}

/** Answers a PUT with the target it got, and records the bodies. */
function echoTarget(nutrient: string, puts: unknown[]) {
  return (body: unknown) => {
    puts.push(body)
    return { body: { nutrient, ...(body as object) } }
  }
}

function group(name: string) {
  return screen.getByRole('group', { name })
}

beforeEach(() => {
  window.history.replaceState(null, '', '/#targets')
})

afterEach(() => {
  window.history.replaceState(null, '', '/')
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('Targets screen', () => {
  it('shows the current targets with their units', async () => {
    mockApi(BASE_ROUTES)
    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Daily targets' })).toBeInTheDocument()
    await screen.findByRole('form', { name: 'Daily targets' })
    expect(within(group('Calories (kcal)')).getByLabelText('Min')).toHaveValue(1800)
    expect(within(group('Calories (kcal)')).getByLabelText('Max')).toHaveValue(2200)
    expect(within(group('Protein (g)')).getByLabelText('Max')).toHaveValue(null)
    expect(within(group('Water (ml)')).getByLabelText('Min')).toHaveValue(2000)
    expect(within(group('Fiber (g)')).getByText('Not shown on the dashboard yet.')).toBeInTheDocument()
  })

  it('saves only the changed targets and returns to the dashboard', async () => {
    const proteinPuts: unknown[] = []
    const saltPuts: unknown[] = []
    const fetchMock = mockApi({
      ...BASE_ROUTES,
      'PUT /api/targets/daily/PROTEIN': echoTarget('PROTEIN', proteinPuts),
      'PUT /api/targets/daily/SALT': echoTarget('SALT', saltPuts),
    })
    render(<App />)
    await screen.findByRole('form', { name: 'Daily targets' })

    fireEvent.change(within(group('Protein (g)')).getByLabelText('Min'), { target: { value: '130.5' } })
    fireEvent.change(within(group('Protein (g)')).getByLabelText('Max'), { target: { value: '180' } })
    // Clearing both bounds removes the target.
    fireEvent.change(within(group('Salt (g)')).getByLabelText('Max'), { target: { value: '' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))

    await waitFor(() => expect(screen.queryByRole('form', { name: 'Daily targets' })).not.toBeInTheDocument())
    expect(proteinPuts).toEqual([{ min: 130.5, max: 180 }])
    expect(saltPuts).toEqual([{ min: null, max: null }])
    expect(calls(fetchMock).filter((call) => call.startsWith('PUT'))).toHaveLength(2)
    expect(window.location.hash).toBe('')
    // The dashboard loads again, so the progress bars use the new targets.
    expect(await screen.findByRole('progressbar', { name: 'Protein' })).toBeInTheDocument()
  })

  it('refuses a min above the max without calling the backend', async () => {
    const fetchMock = mockApi(BASE_ROUTES)
    render(<App />)
    await screen.findByRole('form', { name: 'Daily targets' })

    fireEvent.change(within(group('Calories (kcal)')).getByLabelText('Min'), { target: { value: '2500' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Calories: the min must not be above the max')
    expect(calls(fetchMock).filter((call) => call.startsWith('PUT'))).toHaveLength(0)
  })

  it("shows the backend's reason when a target is refused, and stays on the screen", async () => {
    mockApi({
      ...BASE_ROUTES,
      'PUT /api/targets/daily/CALORIES': () => ({ status: 400, body: { message: 'max must be at most 100000' } }),
    })
    render(<App />)
    await screen.findByRole('form', { name: 'Daily targets' })

    fireEvent.change(within(group('Calories (kcal)')).getByLabelText('Max'), { target: { value: '200000' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Calories: max must be at most 100000')
    expect(screen.getByRole('form', { name: 'Daily targets' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save targets' })).toBeEnabled()
  })

  it('does not send a saved target again when retrying after a failure', async () => {
    const proteinPuts: unknown[] = []
    let saltAttempts = 0
    mockApi({
      ...BASE_ROUTES,
      'PUT /api/targets/daily/PROTEIN': echoTarget('PROTEIN', proteinPuts),
      'PUT /api/targets/daily/SALT': (body: unknown) => {
        saltAttempts++
        return saltAttempts === 1
          ? { status: 503, body: { message: 'Database is starting' } }
          : { body: { nutrient: 'SALT', ...(body as object) } }
      },
    })
    render(<App />)
    await screen.findByRole('form', { name: 'Daily targets' })

    fireEvent.change(within(group('Protein (g)')).getByLabelText('Min'), { target: { value: '140' } })
    fireEvent.change(within(group('Salt (g)')).getByLabelText('Max'), { target: { value: '6' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Salt: Database is starting')

    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))

    await waitFor(() => expect(screen.queryByRole('form', { name: 'Daily targets' })).not.toBeInTheDocument())
    expect(proteinPuts).toHaveLength(1)
    expect(saltAttempts).toBe(2)
  })

  it('does not resend a target the backend rounded, when retrying after a failure', async () => {
    const proteinPuts: unknown[] = []
    let saltAttempts = 0
    mockApi({
      ...BASE_ROUTES,
      'PUT /api/targets/daily/PROTEIN': (body: unknown) => {
        proteinPuts.push(body)
        // The backend keeps 2 decimals.
        return { body: { nutrient: 'PROTEIN', min: 130.56, max: null } }
      },
      'PUT /api/targets/daily/SALT': (body: unknown) => {
        saltAttempts++
        return saltAttempts === 1 ? { status: 503, body: {} } : { body: { nutrient: 'SALT', ...(body as object) } }
      },
    })
    render(<App />)
    await screen.findByRole('form', { name: 'Daily targets' })

    const proteinMin = within(group('Protein (g)')).getByLabelText('Min')
    fireEvent.change(proteinMin, { target: { value: '130.555' } })
    fireEvent.change(within(group('Salt (g)')).getByLabelText('Max'), { target: { value: '6' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Salt:')
    expect(proteinMin).toHaveValue(130.56)

    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))

    await waitFor(() => expect(screen.queryByRole('form', { name: 'Daily targets' })).not.toBeInTheDocument())
    expect(proteinPuts).toHaveLength(1)
  })

  it('refuses a negative value', async () => {
    const fetchMock = mockApi(BASE_ROUTES)
    render(<App />)
    await screen.findByRole('form', { name: 'Daily targets' })

    const fatMax = within(group('Fat (g)')).getByLabelText('Max')
    fireEvent.change(fatMax, { target: { value: '-3' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save targets' }))

    // The browser's own check (min="0") stops the form before anything is sent.
    expect(fatMax).toBeInvalid()
    expect(calls(fetchMock).filter((call) => call.startsWith('PUT'))).toHaveLength(0)
  })

  it('offers a retry when the targets cannot be loaded', async () => {
    let loads = 0
    mockApi({
      ...BASE_ROUTES,
      'GET /api/targets/daily': () => {
        loads++
        return loads === 1 ? { status: 500, body: {} } : { body: TARGETS }
      },
    })
    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Request failed (HTTP 500)')
    fireEvent.click(screen.getByRole('button', { name: 'Retry' }))

    expect(await screen.findByRole('form', { name: 'Daily targets' })).toBeInTheDocument()
  })

  it('is opened from the dashboard', async () => {
    window.history.replaceState(null, '', '/')
    mockApi(BASE_ROUTES)
    render(<App />)

    const link = await screen.findByRole('link', { name: 'Targets' })
    expect(link).toHaveAttribute('href', '#targets')
    window.history.pushState(null, '', '/#targets')
    window.dispatchEvent(new HashChangeEvent('hashchange'))

    expect(await screen.findByRole('form', { name: 'Daily targets' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to today' })).toHaveAttribute('href', '#')
  })
})
