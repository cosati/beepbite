import { Cell, Pie, PieChart } from 'recharts'
import type { Nutrient, NutrientSummary } from '../api.ts'
import { formatNumber } from '../format.ts'

/** Energy per gram (Atwater factors). */
const MACROS: { nutrient: Nutrient; label: string; kcalPerGram: number; color: string }[] = [
  { nutrient: 'PROTEIN', label: 'Protein', kcalPerGram: 4, color: '#3f7d58' },
  { nutrient: 'CARBOHYDRATES', label: 'Carbohydrates', kcalPerGram: 4, color: '#e0a83b' },
  { nutrient: 'FAT', label: 'Fat', kcalPerGram: 9, color: '#c8553d' },
]

export interface MacroSlice {
  label: string
  kcal: number
  percent: number
  color: string
}

/** Calories from protein, carbohydrates and fat, with each one's share of their sum. */
export function macroSlices(nutrients: NutrientSummary[]): MacroSlice[] {
  const slices = MACROS.map((macro) => {
    const grams = nutrients.find((line) => line.nutrient === macro.nutrient)?.consumed ?? 0
    return { label: macro.label, kcal: grams * macro.kcalPerGram, color: macro.color }
  })
  const total = slices.reduce((sum, slice) => sum + slice.kcal, 0)
  return slices.map((slice) => ({ ...slice, percent: total > 0 ? (slice.kcal / total) * 100 : 0 }))
}

export function MacroDonut({ nutrients, isToday = true }: { nutrients: NutrientSummary[]; isToday?: boolean }) {
  const slices = macroSlices(nutrients)
  const total = slices.reduce((sum, slice) => sum + slice.kcal, 0)

  if (total === 0) {
    return (
      <p className="empty">
        {isToday
          ? 'No calories from protein, carbohydrates or fat yet today.'
          : 'No calories from protein, carbohydrates or fat on this day.'}
      </p>
    )
  }

  return (
    <div className="donut">
      <div className="donut-chart" aria-hidden="true">
        <PieChart width={180} height={180}>
          <Pie
            data={slices}
            dataKey="kcal"
            nameKey="label"
            innerRadius={56}
            outerRadius={84}
            startAngle={90}
            endAngle={-270}
            stroke="none"
            isAnimationActive={false}
          >
            {slices.map((slice) => (
              <Cell key={slice.label} fill={slice.color} />
            ))}
          </Pie>
        </PieChart>
        <div className="donut-center">
          <strong>{formatNumber(total, 0)}</strong>
          <span>kcal from macros</span>
        </div>
      </div>
      <ul className="donut-legend" aria-label="Calories by macronutrient">
        {slices.map((slice) => (
          <li key={slice.label}>
            <span className="swatch" style={{ background: slice.color }} />
            <span className="legend-label">{slice.label}</span>
            <span className="legend-value">
              {formatNumber(slice.percent, 0)}% ({formatNumber(slice.kcal, 0)} kcal)
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}
