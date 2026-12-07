import type { NutrientSummary } from '../api.ts'
import { DASHBOARD_NUTRIENTS, NUTRIENT_LABELS, formatNumber, nutrientUnit } from '../format.ts'

const STATUS_TEXT = {
  NO_TARGET: 'No target',
  BELOW_MIN: 'Below target',
  IN_RANGE: 'On target',
  ABOVE_MAX: 'Above limit',
} as const

/** The target as text, such as "min 120 g", "max 5 g" or "1,800 to 2,200 kcal". */
function targetText(line: NutrientSummary): string {
  const unit = nutrientUnit(line.nutrient)
  if (line.min !== null && line.max !== null) {
    return `${formatNumber(line.min)} to ${formatNumber(line.max)} ${unit}`
  }
  if (line.min !== null) {
    return `min ${formatNumber(line.min)} ${unit}`
  }
  if (line.max !== null) {
    return `max ${formatNumber(line.max)} ${unit}`
  }
  return 'no target'
}

function ProgressBar({ line }: { line: NutrientSummary }) {
  const label = NUTRIENT_LABELS[line.nutrient]
  const unit = nutrientUnit(line.nutrient)
  // The bar is full at the max, or at the min when there is no max.
  const scale = line.max ?? line.min
  const percent = scale ? Math.min(line.consumed / scale, 1) * 100 : 0
  const minMarker = line.min !== null && line.max ? (line.min / line.max) * 100 : null
  const statusClass = line.status.toLowerCase().replace('_', '-')

  return (
    <li className={`progress ${statusClass}`}>
      <div className="progress-head">
        <span className="progress-label">{label}</span>
        <span className="progress-value">
          {formatNumber(line.consumed)} {unit}
        </span>
      </div>
      <div
        className="progress-track"
        role="progressbar"
        aria-label={label}
        aria-valuemin={0}
        aria-valuemax={scale ?? undefined}
        aria-valuenow={line.consumed}
        aria-valuetext={`${formatNumber(line.consumed)} ${unit}, ${STATUS_TEXT[line.status].toLowerCase()}`}
      >
        <div className="progress-fill" style={{ width: `${percent}%` }} />
        {minMarker !== null && <div className="progress-min" style={{ left: `${minMarker}%` }} />}
      </div>
      <div className="progress-foot">
        <span>{targetText(line)}</span>
        {line.status !== 'NO_TARGET' && <span className="progress-status">{STATUS_TEXT[line.status]}</span>}
      </div>
      {line.entriesWithoutValue > 0 && (
        <p className="progress-note">
          {line.entriesWithoutValue === 1 ? '1 entry has' : `${line.entriesWithoutValue} entries have`} no{' '}
          {label.toLowerCase()} value, so the total may be low.
        </p>
      )}
    </li>
  )
}

export function ProgressBars({ nutrients }: { nutrients: NutrientSummary[] }) {
  const lines = DASHBOARD_NUTRIENTS.map((nutrient) => nutrients.find((line) => line.nutrient === nutrient)).filter(
    (line): line is NutrientSummary => line !== undefined,
  )
  return (
    <ul className="progress-list">
      {lines.map((line) => (
        <ProgressBar key={line.nutrient} line={line} />
      ))}
    </ul>
  )
}
