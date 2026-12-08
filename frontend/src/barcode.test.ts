import { describe, expect, it } from 'vitest'
import { checkBarcode } from './barcode.ts'

describe('checkBarcode', () => {
  it('accepts a valid EAN-13', () => {
    expect(checkBarcode('4006381333931')).toEqual({ ok: true, barcode: '4006381333931' })
  })

  it('accepts a valid EAN-8', () => {
    expect(checkBarcode('96385074')).toEqual({ ok: true, barcode: '96385074' })
  })

  it('stores UPC-A as EAN-13 with a leading 0', () => {
    expect(checkBarcode('036000291452')).toEqual({ ok: true, barcode: '0036000291452' })
  })

  it('ignores spaces', () => {
    expect(checkBarcode(' 4 006381 333931 ')).toEqual({ ok: true, barcode: '4006381333931' })
  })

  it.each([
    ['', 'Enter a barcode'],
    ['   ', 'Enter a barcode'],
    ['40063813339a1', 'A barcode has digits only'],
    ['400638133393', 'The check digit is wrong. Check the code for typos'],
    ['4006381333932', 'The check digit is wrong. Check the code for typos'],
    ['96385075', 'The check digit is wrong. Check the code for typos'],
    ['1234567', 'A barcode has 8, 12 or 13 digits'],
    ['40063813339310', 'A barcode has 8, 12 or 13 digits'],
  ])('refuses %j', (input, message) => {
    expect(checkBarcode(input)).toEqual({ ok: false, message })
  })
})
