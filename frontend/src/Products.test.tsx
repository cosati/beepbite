import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'
import type { ProductDetails, ProductListItem, ProductPage } from './api.ts'
import { CHEESE, CHEESE_ENTRY, SUMMARY, WATER, calls, mockApi } from './test-api.ts'

function item(id: number, name: string, extra: Partial<ProductListItem> = {}): ProductListItem {
  return {
    id, name, brand: null, barcode: null, source: 'MANUAL', baseUnit: 'GRAM',
    caloriesPer100: 100, userEdited: false, builtin: false, ...extra,
  }
}

function page(items: ProductListItem[], hasMore = false, number = 0): ProductPage {
  return { items, page: number, size: 50, hasMore }
}

const CHEESE_DETAILS: ProductDetails = {
  ...CHEESE,
  brand: 'Dairy Farm',
  barcode: '4006381333931',
  source: 'OPENFOODFACTS',
  caloriesPer100: 350,
  proteinPer100: 25,
  fatPer100: 27,
  carbohydratesPer100: 1.5,
  saltPer100: 1.8,
  waterPer100: null,
  sugarsPer100: 0.5,
  saturatedFatPer100: null,
  fiberPer100: null,
  servingSize: 30,
  incomplete: false,
  userEdited: false,
}

const ROUTES = {
  'GET /api/summary/daily': SUMMARY,
  'GET /api/entries': [CHEESE_ENTRY],
  'GET /api/products/water': WATER,
  'GET /api/products/12': CHEESE_DETAILS,
  'GET /api/products?query=&page=0': page([
    item(12, 'Cheese', { brand: 'Dairy Farm', barcode: '4006381333931', caloriesPer100: 350, userEdited: true }),
    item(1, 'Water', { baseUnit: 'MILLILITER', caloriesPer100: 0, builtin: true, source: 'BUILTIN' }),
  ]),
}

function openAt(hash: string) {
  window.history.replaceState(null, '', `/${hash}`)
}

function navigate(hash: string) {
  window.history.pushState(null, '', `/${hash}`)
  window.dispatchEvent(new HashChangeEvent('hashchange'))
}

beforeEach(() => openAt(''))

afterEach(() => {
  openAt('')
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('Products page', () => {
  it('is opened from the dashboard and lists the products', async () => {
    mockApi(ROUTES)
    render(<App />)

    expect(await screen.findByRole('link', { name: 'Products' })).toHaveAttribute('href', '#products')
    navigate('#products')

    // The dashboard's entry also links to the product, so wait for the list itself.
    const cheese = await screen.findByRole('link', { name: /Cheese.*Dairy Farm/ })
    expect(cheese).toHaveAttribute('href', '#product=12')
    expect(within(cheese).getByText('Dairy Farm · 4006381333931')).toBeInTheDocument()
    expect(within(cheese).getByText('350 kcal / 100 g')).toBeInTheDocument()
    expect(within(cheese).getByText('Edited')).toBeInTheDocument()
    expect(within(screen.getByRole('link', { name: /Water/ })).getByText('Built-in')).toBeInTheDocument()
  })

  it('searches once typing pauses, with the latest text', async () => {
    openAt('#products')
    const fetchMock = mockApi({
      ...ROUTES,
      'GET /api/products?query=ch&page=0': page([item(12, 'Cheese')]),
    })
    render(<App />)
    const search = await screen.findByLabelText('Search')
    await screen.findByRole('link', { name: /Water/ })

    fireEvent.change(search, { target: { value: 'c' } })
    fireEvent.change(search, { target: { value: 'ch' } })

    await waitFor(() => expect(screen.queryByRole('link', { name: /Water/ })).not.toBeInTheDocument())
    expect(screen.getByRole('link', { name: /Cheese/ })).toBeInTheDocument()
    expect(calls(fetchMock)).not.toContain('GET /api/products?query=c&page=0')
  })

  it('says so when nothing matches', async () => {
    openAt('#products')
    mockApi({ ...ROUTES, 'GET /api/products?query=zz&page=0': page([]) })
    render(<App />)

    fireEvent.change(await screen.findByLabelText('Search'), { target: { value: 'zz' } })

    expect(await screen.findByText('No product matches.')).toBeInTheDocument()
  })

  it('shows more products page by page', async () => {
    openAt('#products')
    mockApi({
      ...ROUTES,
      'GET /api/products?query=&page=0': page([item(3, 'Apple')], true),
      'GET /api/products?query=&page=1': page([item(2, 'Banana')], false, 1),
    })
    render(<App />)

    fireEvent.click(await screen.findByRole('button', { name: 'Show more' }))

    expect(await screen.findByRole('link', { name: /Banana/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Apple/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Show more' })).not.toBeInTheDocument()
  })
})

describe('Product editing', () => {
  it('shows every value of the product', async () => {
    openAt('#product=12')
    mockApi(ROUTES)
    render(<App />)

    const form = await screen.findByRole('form', { name: 'Edit Cheese' })
    expect(within(form).getByLabelText('Name')).toHaveValue('Cheese')
    expect(within(form).getByLabelText('Brand (optional)')).toHaveValue('Dairy Farm')
    expect(within(form).getByLabelText('Protein (g)')).toHaveValue(25)
    expect(within(form).getByLabelText('Sugars (g)')).toHaveValue(0.5)
    expect(within(form).getByLabelText('Fiber (g)')).toHaveValue(null)
    expect(within(form).getByLabelText('Portion 1 name')).toHaveValue('slice')
    expect(within(form).getByText(/Barcode 4006381333931/)).toBeInTheDocument()
    expect(within(form).getByText(/Past entries of this product change too/)).toBeInTheDocument()
  })

  it('saves new values and portions, then returns to the list', async () => {
    openAt('#product=12')
    const updates: unknown[] = []
    mockApi({
      ...ROUTES,
      'PUT /api/products/12': (body: unknown) => {
        updates.push(body)
        return { body: CHEESE_DETAILS }
      },
    })
    render(<App />)
    const form = await screen.findByRole('form', { name: 'Edit Cheese' })

    fireEvent.change(within(form).getByLabelText('Name'), { target: { value: ' Cheddar ' } })
    fireEvent.change(within(form).getByLabelText('Brand (optional)'), { target: { value: '' } })
    fireEvent.change(within(form).getByLabelText('Protein (g)'), { target: { value: '24.5' } })
    fireEvent.change(within(form).getByLabelText('Fiber (g)'), { target: { value: '0' } })
    // Rename the slice, remove the block, add a cube.
    fireEvent.change(within(form).getByLabelText('Portion 1 name'), { target: { value: 'thin slice' } })
    fireEvent.change(within(form).getByLabelText('Portion 1 in g'), { target: { value: '15' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Remove portion 2' }))
    fireEvent.click(within(form).getByRole('button', { name: '+ Add a portion' }))
    fireEvent.change(within(form).getByLabelText('Portion 2 name'), { target: { value: 'cube' } })
    fireEvent.change(within(form).getByLabelText('Portion 2 in g'), { target: { value: '10' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    await waitFor(() => expect(updates).toHaveLength(1))
    expect(updates[0]).toEqual({
      name: 'Cheddar',
      brand: null,
      caloriesPer100: 350,
      proteinPer100: 24.5,
      fatPer100: 27,
      carbohydratesPer100: 1.5,
      saltPer100: 1.8,
      waterPer100: null,
      sugarsPer100: 0.5,
      saturatedFatPer100: null,
      fiberPer100: 0,
      servingSize: 30,
      units: [
        { id: 31, name: 'thin slice', amount: 15 },
        { id: null, name: 'cube', amount: 10 },
      ],
    })
    // Opened directly, so there is no earlier screen: the product list follows.
    expect(await screen.findByRole('heading', { name: 'Products' })).toBeInTheDocument()
    expect(window.location.hash).toBe('#products')
  })

  it('goes back to the screen it was opened from after saving', async () => {
    mockApi({ ...ROUTES, 'PUT /api/products/12': { body: CHEESE_DETAILS } })
    render(<App />)
    await screen.findByRole('heading', { name: "Today's progress" })

    navigate('#product=12')
    fireEvent.click(await screen.findByRole('button', { name: 'Save product' }))

    expect(await screen.findByRole('heading', { name: "Today's progress" })).toBeInTheDocument()
  })

  it("shows the backend's reason when a change is refused and stays on the form", async () => {
    openAt('#product=12')
    mockApi({
      ...ROUTES,
      'PUT /api/products/12': () => ({
        status: 409,
        body: { message: 'The portion "block" is used by 2 entries and cannot be removed' },
      }),
    })
    render(<App />)
    const form = await screen.findByRole('form', { name: 'Edit Cheese' })

    fireEvent.click(within(form).getByRole('button', { name: 'Remove portion 2' }))
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The portion "block" is used by 2 entries')
    expect(screen.getByRole('form', { name: 'Edit Cheese' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save product' })).toBeEnabled()
  })

  it('refuses an empty name without calling the backend', async () => {
    openAt('#product=12')
    const fetchMock = mockApi(ROUTES)
    render(<App />)
    const form = await screen.findByRole('form', { name: 'Edit Cheese' })

    fireEvent.change(within(form).getByLabelText('Name'), { target: { value: '  ' } })
    fireEvent.submit(form)

    expect(await screen.findByRole('alert')).toHaveTextContent('Enter a name')
    expect(calls(fetchMock).some((call) => call.startsWith('PUT'))).toBe(false)
  })

  it('does not offer to edit the built-in water product', async () => {
    openAt('#product=1')
    mockApi({ ...ROUTES, 'GET /api/products/1': { ...CHEESE_DETAILS, ...WATER, source: 'BUILTIN' } })
    render(<App />)

    expect(await screen.findByText('Water is built in and cannot be edited.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save product' })).not.toBeInTheDocument()
  })

  it("is opened from an entry's product and from a scan result", async () => {
    mockApi({
      ...ROUTES,
      'POST /api/scans': {
        result: 'KNOWN',
        barcode: '4006381333931',
        product: { ...CHEESE_DETAILS, id: 12 },
      },
      'GET /api/products/12/default-portion': { quantity: 1, unitId: 31, unitName: 'slice', amount: 20 },
    })
    render(<App />)

    expect(await screen.findByRole('link', { name: 'Cheese' })).toHaveAttribute('href', '#product=12')

    navigate('#add')
    fireEvent.change(await screen.findByLabelText('Barcode'), { target: { value: '4006381333931' } })
    fireEvent.click(screen.getByRole('button', { name: 'Look up' }))

    expect(await screen.findByRole('link', { name: 'Edit this product' })).toHaveAttribute('href', '#product=12')
  })
})
