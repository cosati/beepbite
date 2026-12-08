// Barcode checks done before a scan is sent. The backend validates again (see docs/api.md).

export type BarcodeCheck = { ok: true; barcode: string } | { ok: false; message: string }

/** True when the last digit is the right GS1 check digit (EAN-13, EAN-8 and UPC-A use the same rule). */
function hasValidCheckDigit(digits: string): boolean {
  let sum = 0
  // Weights 3, 1, 3, 1... counted from the digit next to the check digit.
  for (let index = digits.length - 2, weight = 3; index >= 0; index--, weight = 4 - weight) {
    sum += Number(digits[index]) * weight
  }
  return (10 - (sum % 10)) % 10 === Number(digits[digits.length - 1])
}

/**
 * Validates a typed EAN-13, EAN-8 or UPC-A code and normalizes it like the backend:
 * spaces are ignored, and UPC-A (12 digits) becomes EAN-13 with a leading 0.
 */
export function checkBarcode(input: string): BarcodeCheck {
  const digits = input.replace(/\s+/g, '')
  if (digits === '') {
    return { ok: false, message: 'Enter a barcode' }
  }
  if (!/^\d+$/.test(digits)) {
    return { ok: false, message: 'A barcode has digits only' }
  }
  if (digits.length !== 8 && digits.length !== 12 && digits.length !== 13) {
    return { ok: false, message: 'A barcode has 8, 12 or 13 digits' }
  }
  if (!hasValidCheckDigit(digits)) {
    return { ok: false, message: 'The check digit is wrong. Check the code for typos' }
  }
  return { ok: true, barcode: digits.length === 12 ? `0${digits}` : digits }
}
