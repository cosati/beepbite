import { addDays, isCalendarDate } from '../format.ts'

/**
 * The earliest day the picker accepts. While a year is typed on a desktop, the field reports each
 * keystroke as a full date (year 0002, 0020, 0202...). Ignoring those keeps them out of the history.
 */
export const FIRST_DAY = '2000-01-01'

interface Props {
  /** The shown day, YYYY-MM-DD. */
  day: string
  /** Today in the configured zone. No later day can be chosen. */
  today: string
  onChange: (day: string) => void
}

/** Previous and next day, a date picker, and a way back to today. */
export function DayNav({ day, today, onChange }: Props) {
  const isToday = day >= today
  return (
    <nav className="day-nav" aria-label="Day">
      <button type="button" onClick={() => onChange(addDays(day, -1))} disabled={day <= FIRST_DAY}
        aria-label="Previous day">
        ‹
      </button>
      <input
        type="date"
        aria-label="Shown day"
        value={day}
        min={FIRST_DAY}
        max={today}
        onChange={(event) => {
          const value = event.target.value
          // Some browsers ignore max, so a later day is clamped here.
          if (isCalendarDate(value) && value >= FIRST_DAY) {
            onChange(value > today ? today : value)
          }
        }}
      />
      <button type="button" onClick={() => onChange(addDays(day, 1))} disabled={isToday} aria-label="Next day">
        ›
      </button>
      {!isToday && (
        <button type="button" className="primary" onClick={() => onChange(today)}>
          Today
        </button>
      )}
    </nav>
  )
}
