import { useEffect, useRef, useState, type KeyboardEvent } from 'react'
import { api, messageOf, type ProductListItem } from '../api.ts'
import { formatKcalPer100 } from '../format.ts'
import { SEARCH_DELAY_MS } from './ProductsPage.tsx'

/** Typed characters needed before local products are suggested. */
const MIN_SUGGEST_LENGTH = 2
const MAX_SUGGESTIONS = 10

interface Props {
  onPick: (product: ProductListItem) => void
  /** Nothing fits: create a product with the typed name. */
  onCreate: (name: string) => void
}

/**
 * A name field that suggests local products as you type (name, brand or barcode, ignoring case). Works
 * with the keyboard (arrows, Enter, Escape) and by tapping a suggestion. Open Food Facts is not
 * searched here: its search allows only about 10 requests a minute.
 */
export function ProductSuggest({ onPick, onCreate }: Props) {
  const [text, setText] = useState('')
  // The answer for the current text, null while there is none.
  const [items, setItems] = useState<ProductListItem[] | null>(null)
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  const [error, setError] = useState<string | null>(null)
  // Only the latest search may show its answer.
  const latestSearch = useRef(0)

  useEffect(() => {
    const searchNumber = ++latestSearch.current
    const query = text.trim()
    setItems(null)
    setActive(-1)
    setError(null)
    if (query.length < MIN_SUGGEST_LENGTH) {
      return
    }
    const timer = window.setTimeout(() => {
      api
        .suggestions(query, MAX_SUGGESTIONS)
        .then((answer) => {
          if (searchNumber === latestSearch.current) {
            setItems(answer.items)
            setError(null)
          }
        })
        .catch((caught) => {
          if (searchNumber === latestSearch.current) {
            setError(messageOf(caught, 'Could not search the products'))
          }
        })
    }, SEARCH_DELAY_MS)
    return () => window.clearTimeout(timer)
  }, [text])

  useEffect(
    () => () => {
      // Ignore answers that arrive after leaving the screen.
      latestSearch.current++
    },
    [],
  )

  function pick(product: ProductListItem) {
    setOpen(false)
    setActive(-1)
    onPick(product)
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    const count = items?.length ?? 0
    if (event.key === 'ArrowDown' && count > 0) {
      event.preventDefault()
      setOpen(true)
      setActive((current) => (current + 1) % count)
    } else if (event.key === 'ArrowUp' && count > 0) {
      event.preventDefault()
      setOpen(true)
      setActive((current) => (current <= 0 ? count - 1 : current - 1))
    } else if (event.key === 'Enter' && open && items && active >= 0) {
      event.preventDefault()
      pick(items[active])
    } else if (event.key === 'Escape') {
      setOpen(false)
      setActive(-1)
    }
  }

  const listShown = open && items !== null && items.length > 0
  const activeItem = listShown && active >= 0 ? items[active] : null

  return (
    <div className="suggest stack">
      <label>
        Product name
        <input value={text} maxLength={100} autoComplete="off" placeholder="Apple, bread, soup…"
          role="combobox" aria-autocomplete="list" aria-expanded={listShown} aria-controls={listShown ? 'product-suggestions' : undefined}
          aria-activedescendant={activeItem ? `suggestion-${activeItem.id}` : undefined}
          onChange={(event) => {
            setText(event.target.value)
            setOpen(true)
          }}
          onFocus={() => setOpen(true)}
          onBlur={() => setOpen(false)}
          onKeyDown={onKeyDown} />
      </label>
      {listShown && (
        <ul id="product-suggestions" role="listbox" aria-label="Suggestions" className="suggestions">
          {items.map((product, index) => (
            <li key={product.id} id={`suggestion-${product.id}`} role="option" aria-selected={index === active}
              // Keep the focus in the field, so the list stays open until the click picks.
              onMouseDown={(event) => event.preventDefault()}
              onClick={() => pick(product)}>
              <span className="product-name">{product.name}</span>
              {product.brand && <span className="product-meta">{product.brand}</span>}
              <span className="product-kcal">{formatKcalPer100(product.caloriesPer100, product.baseUnit)}</span>
            </li>
          ))}
        </ul>
      )}
      {error && <p className="field-error" role="alert">{error}</p>}
      {items !== null && items.length === 0 && <p className="empty" role="status">No product matches.</p>}
      <button type="button" onClick={() => onCreate(text.trim())}>
        {items === null ? 'New product' : 'Create a product'}
      </button>
    </div>
  )
}
