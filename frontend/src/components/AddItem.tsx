import { useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { ApiError, api, messageOf, type ProductListItem, type ScanResult } from '../api.ts'
import { checkBarcode } from '../barcode.ts'
import { LogProduct } from './LogProduct.tsx'
import { ManualProductForm } from './ManualProductForm.tsx'
import { ProductSuggest } from './ProductSuggest.tsx'

interface Props {
  /** Called after an entry was added. */
  onLogged: () => void
}

/** A scan answer, a product created here, or a product picked from the name suggestions. */
type Outcome = ScanResult | { result: 'CREATED' | 'PICKED'; barcode: string | null; product: { id: number; name: string } }

type Tone = 'success' | 'warning' | 'error'

function bannerOf(outcome: Outcome): { tone: Tone; text: string } {
  switch (outcome.result) {
    case 'KNOWN':
      return { tone: 'success', text: `Found: ${outcome.product?.name}` }
    case 'NEW':
      return { tone: 'success', text: `New product saved: ${outcome.product?.name}` }
    case 'CREATED':
      return { tone: 'success', text: `Product saved: ${outcome.product.name}` }
    case 'PICKED':
      return { tone: 'success', text: `Chosen: ${outcome.product.name}` }
    case 'NOT_FOUND':
      return { tone: 'warning', text: `No product found for ${outcome.barcode}. Add it below.` }
    case 'ERROR':
      return { tone: 'error', text: 'The product lookup is not available right now. Nothing was saved. Try again later.' }
    case 'NO_BARCODE':
      return { tone: 'error', text: 'No barcode found in the photo. Try another photo, or type the code.' }
  }
}

/** Short buzz for success, a double buzz otherwise, on phones that support it. */
function vibrate(tone: Tone) {
  if (typeof navigator.vibrate === 'function') {
    navigator.vibrate(tone === 'success' ? 80 : [80, 60, 80])
  }
}

/**
 * Adds an item by typed barcode, barcode photo or product name, then logs it. Offers the manual
 * product form for an unknown barcode, and on its own for products without one.
 */
export function AddItem({ onLogged }: Props) {
  const [code, setCode] = useState('')
  const [codeError, setCodeError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [outcome, setOutcome] = useState<Outcome | null>(null)
  // The product form opened on its own, with the typed name. `key` starts a fresh form each time.
  const [draft, setDraft] = useState<{ name: string; key: number } | null>(null)
  const [error, setError] = useState<string | null>(null)
  const codeInput = useRef<HTMLInputElement>(null)
  // Picking a name or opening the product form while a scan runs wins over the scan's answer.
  const latestAction = useRef(0)

  async function run(scan: () => Promise<ScanResult>) {
    const actionNumber = ++latestAction.current
    setBusy(true)
    setError(null)
    setOutcome(null)
    setDraft(null)
    try {
      const answer = await scan()
      if (actionNumber !== latestAction.current) {
        return
      }
      setOutcome(answer)
      vibrate(bannerOf(answer).tone)
      if (answer.result === 'NO_BARCODE') {
        codeInput.current?.focus()
      }
    } catch (caught) {
      if (actionNumber !== latestAction.current) {
        return
      }
      setError(
        caught instanceof ApiError && caught.status === 413
          ? 'The photo is too large. Take a smaller one.'
          : messageOf(caught, 'The scan failed'),
      )
      vibrate('error')
    } finally {
      setBusy(false)
    }
  }

  function submitCode(event: FormEvent) {
    event.preventDefault()
    const check = checkBarcode(code)
    if (!check.ok) {
      setCodeError(check.message)
      return
    }
    setCodeError(null)
    run(() => api.scan(check.barcode, 'MANUAL'))
  }

  function choosePhoto(event: ChangeEvent<HTMLInputElement>) {
    const photo = event.target.files?.[0]
    // Clear the field so choosing the same file again scans it again.
    event.target.value = ''
    if (photo) {
      run(() => api.scanPhoto(photo))
    }
  }

  function pickProduct(product: ProductListItem) {
    latestAction.current++
    setError(null)
    setDraft(null)
    setOutcome({ result: 'PICKED', barcode: product.barcode, product })
  }

  function createProduct(name: string) {
    latestAction.current++
    setError(null)
    setOutcome(null)
    setDraft((current) => ({ name, key: (current?.key ?? 0) + 1 }))
  }

  const banner = outcome && bannerOf(outcome)
  const productId = outcome?.product && outcome.result !== 'NOT_FOUND' ? outcome.product.id : null

  return (
    <div className="dashboard">
      <section className="card" aria-labelledby="scan-title">
        <h2 id="scan-title">Scan a barcode</h2>
        <form className="stack" onSubmit={submitCode} noValidate>
          <label>
            Barcode
            <input ref={codeInput} value={code} inputMode="numeric" autoComplete="off" placeholder="EAN-13, EAN-8 or UPC-A"
              aria-invalid={codeError !== null} aria-describedby={codeError ? 'code-error' : undefined}
              onChange={(event) => setCode(event.target.value)} />
          </label>
          {codeError && <p id="code-error" className="field-error">{codeError}</p>}
          <button type="submit" className="primary" disabled={busy}>Look up</button>
        </form>

        <div className="photo-upload">
          <label className={`button${busy ? ' disabled' : ''}`}>
            Take or upload a photo
            {/* `capture` opens the camera on phones. Desktop browsers show a file picker. */}
            <input type="file" accept="image/*" capture="environment" className="visually-hidden"
              disabled={busy} onChange={choosePhoto} />
          </label>
          <p className="empty">Fill the frame with the barcode, keep it flat, use good light.</p>
        </div>
        {busy && <p className="empty" role="status">Looking up…</p>}
      </section>

      <section className="card" aria-labelledby="name-title">
        <h2 id="name-title">Find by name</h2>
        <ProductSuggest onPick={pickProduct} onCreate={createProduct} />
      </section>

      {draft && (
        <section className="card" aria-labelledby="new-product-title">
          <h2 id="new-product-title">New product</h2>
          {error && <div className="banner error" role="alert">{error}</div>}
          <ManualProductForm
            key={draft.key}
            initialName={draft.name}
            onCreated={(product) => {
              setError(null)
              setDraft(null)
              setOutcome({ result: 'CREATED', barcode: null, product })
            }}
            onError={setError}
          />
        </section>
      )}

      {(banner || (error && !draft)) && (
        <section className="card" aria-labelledby="result-title">
          <h2 id="result-title">Result</h2>
          {error && <div className="banner error" role="alert">{error}</div>}
          {banner && <div className={`banner ${banner.tone}`} role="status">{banner.text}</div>}
          {(outcome?.result === 'KNOWN' || outcome?.result === 'NEW') && outcome.product?.incomplete && (
            <p className="progress-note">Some nutrients are missing for this product, so totals may be low.</p>
          )}
          {productId !== null && <LogProduct key={productId} productId={productId} onLogged={onLogged} onError={setError} />}
          {productId !== null && (
            <a className="button" href={`#product=${productId}`}>Edit this product</a>
          )}
          {outcome?.result === 'NOT_FOUND' && (
            <ManualProductForm
              scannedBarcode={outcome.barcode ?? undefined}
              onCreated={(product) => {
                setError(null)
                setOutcome({ result: 'CREATED', barcode: outcome.barcode, product })
              }}
              onBarcodeTaken={() => {
                const barcode = outcome.barcode
                if (barcode) {
                  run(() => api.scan(barcode, 'MANUAL'))
                }
              }}
              onError={setError}
            />
          )}
        </section>
      )}
    </div>
  )
}
