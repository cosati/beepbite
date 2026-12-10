import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'
import type { ProductListItem, ProductPage } from './api.ts'
import { CHEESE, CHEESE_ENTRY, SUMMARY, WATER, calls, mockApi } from './test-api.ts'

function item(id: number, name: string, extra: Partial<ProductListItem> = {}): ProductListItem {
  return {
    id, name, brand: null, barcode: null, source: 'MANUAL', baseUnit: 'GRAM',
    caloriesPer100: 52, userEdited: false, builtin: false, ...extra,
  }
}

function page(items: ProductListItem[]): ProductPage {
  return { items, page: 0, size: 10, hasMore: false }
}

const APPLE = { ...CHEESE, id: 40, name: 'Apple', units: [{ id: 41, name: 'apple', amount: 180 }] }

const ROUTES = {
  'GET /api/summary/daily': SUMMARY,
  'GET /api/entries': [CHEESE_ENTRY],
  'GET /api/products/water': WATER,
  'GET /api/products?query=&page=0': page([item(12, 'Cheese')]),
  'GET /api/products/40': APPLE,
  'GET /api/products/40/default-portion': { quantity: 1, unitId: 41, unitName: 'apple', amount: 180 },
}

const SUGGEST_APPLE = 'GET /api/products?query=ap&page=0&size=10'

function openAt(hash: string) {
  window.history.replaceState(null, '', `/${hash}`)
}

function navigate(hash: string) {
  window.history.pushState(null, '', `/${hash}`)
  window.dispatchEvent(new HashChangeEvent('hashchange'))
}

/** Records the created products and answers with an id. */
function createRoute(created: unknown[]) {
  return (body: unknown) => {
    created.push(body)
    return { body: { ...APPLE, name: (body as { name: string }).name } }
  }
}

function fillAndSave(form: HTMLElement, name: string) {
  fireEvent.change(within(form).getByLabelText('Name'), { target: { value: name } })
  fireEvent.change(within(form).getByLabelText('Calories (kcal)'), { target: { value: '52' } })
  fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))
}

beforeEach(() => openAt(''))

afterEach(() => {
  openAt('')
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('New product on its own', () => {
  it('is added from the products page without a barcode and without logging', async () => {
    openAt('#products')
    const created: unknown[] = []
    let listed = [item(12, 'Cheese')]
    const fetchMock = mockApi({
      ...ROUTES,
      'GET /api/products?query=&page=0': () => ({ body: page(listed) }),
      'POST /api/products': (body: unknown) => {
        listed = [item(40, 'Apple'), ...listed]
        return createRoute(created)(body)
      },
    })
    render(<App />)

    expect(await screen.findByRole('link', { name: 'New product' })).toHaveAttribute('href', '#new-product')
    navigate('#new-product')
    const form = await screen.findByRole('form', { name: 'New product' })
    expect(within(form).getByLabelText('Barcode (optional)')).toHaveValue('')
    fillAndSave(form, ' Apple ')

    await waitFor(() => expect(created).toHaveLength(1))
    expect(created[0]).toMatchObject({ name: 'Apple', barcode: null, caloriesPer100: 52 })
    // Back on the product list, with the new product first.
    expect(await screen.findByRole('link', { name: /Apple/ })).toHaveAttribute('href', '#product=40')
    expect(window.location.hash).toBe('#products')
    expect(calls(fetchMock).some((call) => call.startsWith('POST /api/entries'))).toBe(false)
  })

  it('saves a typed barcode normalized like a scan', async () => {
    openAt('#new-product')
    const created: unknown[] = []
    mockApi({ ...ROUTES, 'POST /api/products': createRoute(created) })
    render(<App />)
    const form = await screen.findByRole('form', { name: 'New product' })

    // UPC-A is stored as EAN-13 with a leading 0.
    fireEvent.change(within(form).getByLabelText('Barcode (optional)'), { target: { value: '0 36000 29145 2' } })
    fillAndSave(form, 'Tissues')

    await waitFor(() => expect(created).toHaveLength(1))
    expect(created[0]).toMatchObject({ name: 'Tissues', barcode: '0036000291452' })
  })

  it('refuses an invalid barcode without calling the backend', async () => {
    openAt('#new-product')
    const fetchMock = mockApi(ROUTES)
    render(<App />)
    const form = await screen.findByRole('form', { name: 'New product' })

    fireEvent.change(within(form).getByLabelText('Barcode (optional)'), { target: { value: '4006381333932' } })
    fillAndSave(form, 'Cheese')

    expect(await screen.findByRole('alert')).toHaveTextContent('The check digit is wrong')
    expect(calls(fetchMock)).not.toContain('POST /api/products')
  })

  it("shows the backend's reason when the barcode is taken", async () => {
    openAt('#new-product')
    mockApi({
      ...ROUTES,
      'POST /api/products': () => ({ status: 409, body: { message: 'A product with barcode 4006381333931 already exists' } }),
    })
    render(<App />)
    const form = await screen.findByRole('form', { name: 'New product' })

    fireEvent.change(within(form).getByLabelText('Barcode (optional)'), { target: { value: '4006381333931' } })
    fillAndSave(form, 'Cheese')

    expect(await screen.findByRole('alert')).toHaveTextContent('A product with barcode 4006381333931 already exists')
    expect(screen.getByRole('button', { name: 'Save product' })).toBeEnabled()
  })

  it('is added from the add-item screen, which then offers to log it', async () => {
    openAt('#add')
    const created: unknown[] = []
    const fetchMock = mockApi({ ...ROUTES, 'POST /api/products': createRoute(created) })
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'New product' }))
    fillAndSave(await screen.findByRole('form', { name: 'New product' }), 'Apple')

    expect(await screen.findByText('Product saved: Apple')).toBeInTheDocument()
    expect(created[0]).toMatchObject({ name: 'Apple', barcode: null })
    expect(await screen.findByRole('form', { name: 'Log Apple' })).toBeInTheDocument()
    expect(calls(fetchMock).some((call) => call.startsWith('POST /api/entries'))).toBe(false)
  })
})

describe('Name suggestions', () => {
  it('waits for two characters and a pause, then lists local products', async () => {
    openAt('#add')
    const fetchMock = mockApi({
      ...ROUTES,
      [SUGGEST_APPLE]: page([item(40, 'Apple', { brand: 'Orchard', caloriesPer100: 52 })]),
    })
    render(<App />)
    const field = await screen.findByRole('combobox', { name: 'Product name' })

    // One character is not searched, even after the pause.
    fireEvent.change(field, { target: { value: 'a' } })
    await new Promise((resolve) => setTimeout(resolve, 400))
    expect(calls(fetchMock).filter((call) => call.includes('size=10'))).toEqual([])

    fireEvent.change(field, { target: { value: 'ap' } })
    // Nothing is sent before the pause.
    await new Promise((resolve) => setTimeout(resolve, 150))
    expect(calls(fetchMock).filter((call) => call.includes('size=10'))).toEqual([])

    const option = await screen.findByRole('option', { name: /Apple/ })
    expect(within(option).getByText('Orchard')).toBeInTheDocument()
    expect(within(option).getByText('52 kcal / 100 g')).toBeInTheDocument()
    expect(field).toHaveAttribute('aria-expanded', 'true')
    expect(calls(fetchMock).filter((call) => call.includes('size=10'))).toEqual([SUGGEST_APPLE])
  })

  it('says so when nothing matches and creates a product with the typed name, without a barcode', async () => {
    openAt('#add')
    const created: unknown[] = []
    mockApi({
      ...ROUTES,
      'GET /api/products?query=kiwi&page=0&size=10': page([]),
      'POST /api/products': createRoute(created),
    })
    render(<App />)

    fireEvent.change(await screen.findByRole('combobox', { name: 'Product name' }), { target: { value: 'kiwi ' } })
    expect(await screen.findByText('No product matches.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Create a product' }))

    const form = await screen.findByRole('form', { name: 'New product' })
    expect(within(form).getByLabelText('Name')).toHaveValue('kiwi')
    fireEvent.change(within(form).getByLabelText('Calories (kcal)'), { target: { value: '61' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    await waitFor(() => expect(created).toHaveLength(1))
    expect(created[0]).toMatchObject({ name: 'kiwi', barcode: null, caloriesPer100: 61 })
  })

  it('shows only the latest answer', async () => {
    openAt('#add')
    const inner = mockApi({
      ...ROUTES,
      [SUGGEST_APPLE]: page([item(41, 'Apricot')]),
      'GET /api/products?query=app&page=0&size=10': page([item(40, 'Apple')]),
    })
    let releaseOld = () => {}
    const oldAnswerHeld = new Promise<void>((resolve) => {
      releaseOld = resolve
    })
    const sent: string[] = []
    vi.stubGlobal('fetch', async (input: RequestInfo | URL, init?: RequestInit) => {
      sent.push(`GET ${String(input)}`)
      if (`GET ${String(input)}` === SUGGEST_APPLE) {
        // The answer for "ap" arrives after the one for "app".
        await oldAnswerHeld
      }
      return inner(input, init)
    })
    render(<App />)
    const field = await screen.findByRole('combobox', { name: 'Product name' })

    fireEvent.change(field, { target: { value: 'ap' } })
    await waitFor(() => expect(sent).toContain(SUGGEST_APPLE))
    fireEvent.change(field, { target: { value: 'app' } })
    expect(await screen.findByRole('option', { name: /Apple/ })).toBeInTheDocument()
    releaseOld()

    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(screen.queryByRole('option', { name: /Apricot/ })).not.toBeInTheDocument()
  })

  it('picks a suggestion with the keyboard and opens the log form', async () => {
    openAt('#add')
    mockApi({ ...ROUTES, [SUGGEST_APPLE]: page([item(41, 'Apricot'), item(40, 'Apple')]) })
    render(<App />)
    const field = await screen.findByRole('combobox', { name: 'Product name' })

    fireEvent.change(field, { target: { value: 'ap' } })
    await screen.findByRole('option', { name: /Apple/ })
    fireEvent.keyDown(field, { key: 'ArrowDown' })
    fireEvent.keyDown(field, { key: 'ArrowDown' })
    expect(screen.getByRole('option', { name: /Apple/ })).toHaveAttribute('aria-selected', 'true')
    expect(field).toHaveAttribute('aria-activedescendant', 'suggestion-40')
    fireEvent.keyDown(field, { key: 'Enter' })

    expect(await screen.findByText('Chosen: Apple')).toBeInTheDocument()
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
    expect(await screen.findByRole('form', { name: 'Log Apple' })).toBeInTheDocument()
  })

  it('keeps a picked product when a slower barcode lookup answers afterwards', async () => {
    openAt('#add')
    const inner = mockApi({
      ...ROUTES,
      [SUGGEST_APPLE]: page([item(40, 'Apple')]),
      'POST /api/scans': { result: 'NOT_FOUND', barcode: '4006381333931', product: null },
    })
    let releaseScan = () => {}
    const scanHeld = new Promise<void>((resolve) => {
      releaseScan = resolve
    })
    vi.stubGlobal('fetch', async (input: RequestInfo | URL, init?: RequestInit) => {
      if (init?.method === 'POST' && String(input) === '/api/scans') {
        await scanHeld
      }
      return inner(input, init)
    })
    render(<App />)

    fireEvent.change(await screen.findByLabelText('Barcode'), { target: { value: '4006381333931' } })
    fireEvent.click(screen.getByRole('button', { name: 'Look up' }))
    fireEvent.change(screen.getByRole('combobox', { name: 'Product name' }), { target: { value: 'ap' } })
    fireEvent.click(await screen.findByRole('option', { name: /Apple/ }))
    expect(await screen.findByText('Chosen: Apple')).toBeInTheDocument()

    releaseScan()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Look up' })).toBeEnabled())
    expect(screen.getByText('Chosen: Apple')).toBeInTheDocument()
    expect(screen.queryByText(/No product found/)).not.toBeInTheDocument()
  })

  it('picks a suggestion by tapping it', async () => {
    openAt('#add')
    mockApi({ ...ROUTES, [SUGGEST_APPLE]: page([item(40, 'Apple')]) })
    render(<App />)

    fireEvent.change(await screen.findByRole('combobox', { name: 'Product name' }), { target: { value: 'ap' } })
    fireEvent.click(await screen.findByRole('option', { name: /Apple/ }))

    expect(await screen.findByText('Chosen: Apple')).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Edit this product' })).toHaveAttribute('href', '#product=40')
  })
})
