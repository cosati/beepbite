import { useEffect, useRef, useState } from 'react'
import { api, messageOf, type ProductListItem } from '../api.ts'
import { baseUnitSymbol, formatNumber } from '../format.ts'

/** How long typing must pause before the list is searched. */
export const SEARCH_DELAY_MS = 300

/** Every product, newest first, with a search on name, brand or barcode. Each opens its edit form. */
export function ProductsPage() {
  const [query, setQuery] = useState('')
  const [items, setItems] = useState<ProductListItem[] | null>(null)
  const [page, setPage] = useState(0)
  const [hasMore, setHasMore] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState<string | null>(null)
  // Only the latest search may update the list, so a slow older answer cannot replace a newer one.
  const latestSearch = useRef(0)

  useEffect(() => {
    const searchNumber = ++latestSearch.current
    const timer = window.setTimeout(
      () => {
        api
          .products(query.trim(), 0)
          .then((answer) => {
            if (searchNumber === latestSearch.current) {
              setItems(answer.items)
              setPage(0)
              setHasMore(answer.hasMore)
              setError(null)
            }
          })
          .catch((caught) => {
            if (searchNumber === latestSearch.current) {
              setError(messageOf(caught, 'Could not load the products'))
            }
          })
      },
      // The first list loads at once.
      items === null ? 0 : SEARCH_DELAY_MS,
    )
    return () => window.clearTimeout(timer)
    // Only a new query searches again. `items` only picks the delay.
  }, [query])

  useEffect(
    () => () => {
      // Ignore answers that arrive after leaving the page.
      latestSearch.current++
    },
    [],
  )

  async function loadMore() {
    const searchNumber = latestSearch.current
    setLoadingMore(true)
    try {
      const answer = await api.products(query.trim(), page + 1)
      if (searchNumber === latestSearch.current) {
        setItems((current) => [...(current ?? []), ...answer.items])
        setPage(answer.page)
        setHasMore(answer.hasMore)
      }
    } catch (caught) {
      if (searchNumber === latestSearch.current) {
        setError(messageOf(caught, 'Could not load more products'))
      }
    } finally {
      setLoadingMore(false)
    }
  }

  return (
    <section className="card stack" aria-label="Product list">
      <label>
        Search
        <input type="search" value={query} placeholder="Name, brand or barcode" maxLength={100}
          onChange={(event) => setQuery(event.target.value)} />
      </label>
      {error && (
        <div className="banner error" role="alert">
          <span>{error}</span>
          <button type="button" onClick={() => setError(null)} aria-label="Dismiss">×</button>
        </div>
      )}
      {items === null && !error && <p className="empty">Loading products…</p>}
      {items !== null && items.length === 0 && (
        <p className="empty">{query.trim() ? 'No product matches.' : 'No products yet.'}</p>
      )}
      {items !== null && items.length > 0 && (
        <ul className="product-list">
          {items.map((product) => (
            <li key={product.id}>
              <a href={`#product=${product.id}`} className="product-link">
                <span className="product-name">{product.name}</span>
                <span className="product-meta">
                  {[product.brand, product.barcode].filter(Boolean).join(' · ') || 'No brand or barcode'}
                </span>
                <span className="product-kcal">
                  {product.caloriesPer100 === null
                    ? '? kcal'
                    : `${formatNumber(product.caloriesPer100, 0)} kcal / 100 ${baseUnitSymbol(product.baseUnit)}`}
                </span>
                {product.builtin && <span className="badge">Built-in</span>}
                {!product.builtin && product.userEdited && <span className="badge">Edited</span>}
              </a>
            </li>
          ))}
        </ul>
      )}
      {hasMore && (
        <button type="button" onClick={loadMore} disabled={loadingMore}>
          {loadingMore ? 'Loading…' : 'Show more'}
        </button>
      )}
    </section>
  )
}
