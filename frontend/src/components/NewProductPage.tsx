import { useState } from 'react'
import { ManualProductForm } from './ManualProductForm.tsx'

interface Props {
  /** Called after the product was saved. Nothing is logged. */
  onCreated: () => void
}

/** Adds a product to the local database on its own, such as fruit or home-made food. */
export function NewProductPage({ onCreated }: Props) {
  const [error, setError] = useState<string | null>(null)

  return (
    <section className="card stack" aria-label="Product details">
      {error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={() => setError(null)} aria-label="Dismiss">×</button>
        </div>
      )}
      <ManualProductForm onCreated={onCreated} onError={setError} />
    </section>
  )
}
