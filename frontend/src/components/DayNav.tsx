import { addDays, isCalendarDate } from '../format.ts'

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
      <button type="button" onClick={() => onChange(addDays(day, -1))} aria-label="Previous day">
        ‹
      </button>
      <input
        type="date"
        aria-label="Shown day"
        value={day}
        max={today}
        onChange={(event) => {
          const value = event.target.value
          if (isCalendarDate(value)) {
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
