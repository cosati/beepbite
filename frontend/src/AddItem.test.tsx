import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'
import type { ScanResult, ScannedProduct } from './api.ts'
import { CHEESE, CHEESE_ENTRY, SUMMARY, WATER, calls, mockApi } from './test-api.ts'

const SCANNED_CHEESE: ScannedProduct = {
  id: 12,
  name: 'Cheese',
  brand: null,
  baseUnit: 'GRAM',
  caloriesPer100: 350,
  proteinPer100: 25,
  fatPer100: 27,
  carbohydratesPer100: 1.5,
  saltPer100: 1.8,
  waterPer100: null,
  servingSize: 30,
  incomplete: false,
}

const BASE_ROUTES = {
  'GET /api/summary/daily': SUMMARY,
  'GET /api/entries': [CHEESE_ENTRY],
  'GET /api/products/water': WATER,
  'GET /api/products/12': CHEESE,
  'GET /api/products/12/default-portion': { quantity: 2, unitId: 31, unitName: 'slice', amount: 40 },
}

function scanAnswer(answer: ScanResult) {
  return () => ({ body: answer })
}

function typeBarcode(code: string) {
  fireEvent.change(screen.getByLabelText('Barcode'), { target: { value: code } })
  fireEvent.click(screen.getByRole('button', { name: 'Look up' }))
}

function photoInput(): HTMLInputElement {
  return screen.getByLabelText('Take or upload a photo') as HTMLInputElement
}

beforeEach(() => {
  window.location.hash = '#add'
})

afterEach(() => {
  window.location.hash = ''
  Reflect.deleteProperty(navigator, 'vibrate')
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('Add item', () => {
  it('opens from the dashboard', async () => {
    window.location.hash = ''
    mockApi(BASE_ROUTES)
    render(<App />)

    fireEvent.click(await screen.findByRole('link', { name: '+ Add item' }))
    window.dispatchEvent(new HashChangeEvent('hashchange'))

    expect(await screen.findByRole('heading', { name: 'Add item' })).toBeInTheDocument()
    expect(screen.getByLabelText('Barcode')).toBeInTheDocument()
  })

  it('refuses a wrong check digit without calling the backend', async () => {
    const fetchMock = mockApi(BASE_ROUTES)
    render(<App />)

    typeBarcode('4006381333932')

    expect(await screen.findByText('The check digit is wrong. Check the code for typos')).toBeInTheDocument()
    expect(calls(fetchMock)).not.toContain('POST /api/scans')
  })

  it('looks up a typed UPC-A as EAN-13 and logs the default portion', async () => {
    const scans: unknown[] = []
    const entries: unknown[] = []
    const fetchMock = mockApi({
      ...BASE_ROUTES,
      'POST /api/scans': (body: unknown) => {
        scans.push(body)
        return { body: { result: 'KNOWN', barcode: '0036000291452', product: SCANNED_CHEESE } }
      },
      'POST /api/entries': (body: unknown) => {
        entries.push(body)
        return { status: 201, body: CHEESE_ENTRY }
      },
    })
    render(<App />)

    typeBarcode('036000291452')

    expect(await screen.findByText('Found: Cheese')).toBeInTheDocument()
    expect(scans).toEqual([{ barcode: '0036000291452', source: 'MANUAL' }])
    const form = await screen.findByRole('form', { name: 'Log Cheese' })
    await waitFor(() => expect(within(form).getByLabelText('Quantity')).toHaveValue(2))
    expect(within(form).getByLabelText('Unit')).toHaveValue('31')

    fireEvent.click(within(form).getByRole('button', { name: 'Add to today' }))

    await waitFor(() => expect(entries).toEqual([{ productId: 12, quantity: 2, unitId: 31 }]))
    // Back on the dashboard, which reloads, without a history entry for the add screen.
    await waitFor(() => expect(window.location.hash).toBe(''))
    expect(await screen.findByRole('heading', { name: 'BeepBite' })).toBeInTheDocument()
    await waitFor(() =>
      expect(calls(fetchMock).filter((call) => call === 'GET /api/summary/daily').length).toBeGreaterThan(1),
    )
  })

  it('says when a provider found a new product, and warns about missing nutrients', async () => {
    mockApi({
      ...BASE_ROUTES,
      'POST /api/scans': scanAnswer({
        result: 'NEW',
        barcode: '4006381333931',
        product: { ...SCANNED_CHEESE, incomplete: true },
      }),
    })
    render(<App />)

    typeBarcode('4006381333931')

    expect(await screen.findByText('New product saved: Cheese')).toBeInTheDocument()
    expect(screen.getByText('Some nutrients are missing for this product, so totals may be low.')).toBeInTheDocument()
  })

  it('uploads a photo and shows its result', async () => {
    const uploads: unknown[] = []
    mockApi({
      ...BASE_ROUTES,
      'POST /api/scans/photo': (body: unknown) => {
        uploads.push(body)
        return { body: { result: 'KNOWN', barcode: '4006381333931', product: SCANNED_CHEESE } }
      },
    })
    render(<App />)

    expect(photoInput()).toHaveAttribute('accept', 'image/*')
    expect(photoInput()).toHaveAttribute('capture', 'environment')
    const photo = new File(['jpeg bytes'], 'barcode.jpg', { type: 'image/jpeg' })
    fireEvent.change(photoInput(), { target: { files: [photo] } })

    expect(await screen.findByText('Found: Cheese')).toBeInTheDocument()
    expect(uploads).toHaveLength(1)
    expect((uploads[0] as FormData).get('photo')).toBe(photo)
  })

  it('offers the typing field when the photo has no barcode', async () => {
    mockApi({
      ...BASE_ROUTES,
      'POST /api/scans/photo': scanAnswer({ result: 'NO_BARCODE', barcode: null, product: null }),
    })
    render(<App />)

    fireEvent.change(photoInput(), { target: { files: [new File(['x'], 'blurry.jpg', { type: 'image/jpeg' })] } })

    expect(await screen.findByText('No barcode found in the photo. Try another photo, or type the code.')).toBeInTheDocument()
    expect(screen.getByLabelText('Barcode')).toHaveFocus()
  })

  it('says when the photo is too large', async () => {
    mockApi({ ...BASE_ROUTES, 'POST /api/scans/photo': () => ({ status: 413, body: { message: 'too big' } }) })
    render(<App />)

    fireEvent.change(photoInput(), { target: { files: [new File(['x'], 'huge.jpg', { type: 'image/jpeg' })] } })

    expect(await screen.findByRole('alert')).toHaveTextContent('The photo is too large. Take a smaller one.')
  })

  it('shows an error banner when every provider failed', async () => {
    mockApi({ ...BASE_ROUTES, 'POST /api/scans': scanAnswer({ result: 'ERROR', barcode: '4006381333931', product: null }) })
    render(<App />)

    typeBarcode('4006381333931')

    expect(
      await screen.findByText('The product lookup is not available right now. Nothing was saved. Try again later.'),
    ).toBeInTheDocument()
    expect(screen.queryByRole('form', { name: 'New product' })).not.toBeInTheDocument()
  })

  it('vibrates on phones that support it', async () => {
    const vibrate = vi.fn()
    Object.defineProperty(navigator, 'vibrate', { value: vibrate, configurable: true })
    mockApi({ ...BASE_ROUTES, 'POST /api/scans': scanAnswer({ result: 'ERROR', barcode: '4006381333931', product: null }) })
    render(<App />)

    typeBarcode('4006381333931')

    await waitFor(() => expect(vibrate).toHaveBeenCalledWith([80, 60, 80]))
  })

  it('looks the barcode up again when another product took it meanwhile', async () => {
    let scanCount = 0
    mockApi({
      ...BASE_ROUTES,
      'POST /api/scans': () => {
        scanCount++
        return scanCount === 1
          ? { body: { result: 'NOT_FOUND', barcode: '4006381333931', product: null } }
          : { body: { result: 'KNOWN', barcode: '4006381333931', product: SCANNED_CHEESE } }
      },
      'POST /api/products': () => ({ status: 409, body: { message: 'barcode is already used' } }),
    })
    render(<App />)

    typeBarcode('4006381333931')
    const form = await screen.findByRole('form', { name: 'New product' })
    fireEvent.change(within(form).getByLabelText('Name'), { target: { value: 'Cheese' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    expect(await screen.findByText('Found: Cheese')).toBeInTheDocument()
    expect(await screen.findByRole('form', { name: 'Log Cheese' })).toBeInTheDocument()
  })

  it('creates a product by hand for NOT_FOUND, then logs it', async () => {
    const created: unknown[] = []
    mockApi({
      ...BASE_ROUTES,
      'POST /api/scans': scanAnswer({ result: 'NOT_FOUND', barcode: '4006381333931', product: null }),
      'POST /api/products': (body: unknown) => {
        created.push(body)
        return { status: 201, body: CHEESE }
      },
    })
    render(<App />)

    typeBarcode('4006381333931')

    expect(await screen.findByText('No product found for 4006381333931. Add it below.')).toBeInTheDocument()
    const form = screen.getByRole('form', { name: 'New product' })
    expect(within(form).getByText('Barcode 4006381333931')).toBeInTheDocument()
    fireEvent.change(within(form).getByLabelText('Name'), { target: { value: '  Cheese ' } })
    fireEvent.change(within(form).getByLabelText('Calories (kcal)'), { target: { value: '350' } })
    fireEvent.change(within(form).getByLabelText('Protein (g)'), { target: { value: '25' } })
    fireEvent.change(within(form).getByLabelText('Serving size in g (optional)'), { target: { value: '30' } })
    fireEvent.click(within(form).getByRole('button', { name: '+ Add a portion' }))
    fireEvent.change(within(form).getByLabelText('Portion 1 name'), { target: { value: 'slice' } })
    fireEvent.change(within(form).getByLabelText('Portion 1 in g'), { target: { value: '20' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    await waitFor(() => expect(created).toHaveLength(1))
    expect(created[0]).toEqual({
      name: 'Cheese',
      brand: null,
      barcode: '4006381333931',
      baseUnit: 'GRAM',
      caloriesPer100: 350,
      proteinPer100: 25,
      fatPer100: null,
      carbohydratesPer100: null,
      saltPer100: null,
      servingSize: 30,
      units: [{ name: 'slice', amount: 20 }],
    })
    expect(await screen.findByText('Product saved: Cheese')).toBeInTheDocument()
    expect(await screen.findByRole('form', { name: 'Log Cheese' })).toBeInTheDocument()
  })

  it('shows the reason when the backend refuses the manual product', async () => {
    mockApi({
      ...BASE_ROUTES,
      'POST /api/scans': scanAnswer({ result: 'NOT_FOUND', barcode: '4006381333931', product: null }),
      'POST /api/products': () => ({ status: 400, body: { message: 'proteinPer100 must be at most 100' } }),
    })
    render(<App />)

    typeBarcode('4006381333931')
    const form = await screen.findByRole('form', { name: 'New product' })
    fireEvent.change(within(form).getByLabelText('Name'), { target: { value: 'Cheese' } })
    fireEvent.change(within(form).getByLabelText('Protein (g)'), { target: { value: '250' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('proteinPer100 must be at most 100')
    expect(screen.getByRole('form', { name: 'New product' })).toBeInTheDocument()
  })

  it('refuses a portion without a name before saving', async () => {
    const fetchMock = mockApi({
      ...BASE_ROUTES,
      'POST /api/scans': scanAnswer({ result: 'NOT_FOUND', barcode: '4006381333931', product: null }),
    })
    render(<App />)

    typeBarcode('4006381333931')
    const form = await screen.findByRole('form', { name: 'New product' })
    fireEvent.change(within(form).getByLabelText('Name'), { target: { value: 'Cheese' } })
    fireEvent.click(within(form).getByRole('button', { name: '+ Add a portion' }))
    fireEvent.change(within(form).getByLabelText('Portion 1 in g'), { target: { value: '20' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Save product' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Each portion needs a name and an amount in g above 0')
    expect(calls(fetchMock)).not.toContain('POST /api/products')
  })
})
