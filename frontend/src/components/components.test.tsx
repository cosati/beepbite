import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { formatPortion, fromLocalInput, toLocalInput } from '../format.ts'
import { CHEESE_ENTRY, nutrientLine } from '../test-api.ts'
import { macroSlices } from './MacroDonut.tsx'
import { ProgressBars } from './ProgressBars.tsx'

describe('ProgressBars', () => {
  it('shows only the dashboard nutrients, in order', () => {
    render(
      <ProgressBars
        nutrients={[nutrientLine('FIBER', 10), nutrientLine('WATER', 500), nutrientLine('CALORIES', 900)]}
      />,
    )

    const bars = screen.getAllByRole('progressbar')
    expect(bars.map((bar) => bar.getAttribute('aria-label'))).toEqual(['Calories', 'Water'])
  })

  it('fills the bar up to the max and caps it there', () => {
    const { container } = render(
      <ProgressBars nutrients={[nutrientLine('SALT', 7.5, { max: 5, status: 'ABOVE_MAX' })]} />,
    )

    const fill = container.querySelector<HTMLElement>('.progress-fill')
    expect(fill?.style.width).toBe('100%')
    expect(container.querySelector('.progress')).toHaveClass('above-max')
  })

  it('marks the min on a bar that has a min and a max', () => {
    const { container } = render(
      <ProgressBars
        nutrients={[nutrientLine('CALORIES', 1000, { min: 1500, max: 2000, status: 'BELOW_MIN' })]}
      />,
    )

    expect(container.querySelector<HTMLElement>('.progress-fill')?.style.width).toBe('50%')
    expect(container.querySelector<HTMLElement>('.progress-min')?.style.left).toBe('75%')
  })

  it('shows no fill without a target', () => {
    const { container } = render(<ProgressBars nutrients={[nutrientLine('FAT', 40)]} />)

    expect(container.querySelector<HTMLElement>('.progress-fill')?.style.width).toBe('0%')
    expect(screen.getByText('no target')).toBeInTheDocument()
  })
})

describe('macroSlices', () => {
  it('converts grams to kcal and shares', () => {
    const slices = macroSlices([
      nutrientLine('PROTEIN', 25),
      nutrientLine('CARBOHYDRATES', 50),
      nutrientLine('FAT', 0),
    ])

    expect(slices.map((slice) => [slice.label, slice.kcal, Math.round(slice.percent)])).toEqual([
      ['Protein', 100, 33],
      ['Carbohydrates', 200, 67],
      ['Fat', 0, 0],
    ])
  })

  it('has zero shares when nothing was eaten', () => {
    expect(macroSlices([]).every((slice) => slice.percent === 0)).toBe(true)
  })
})

describe('format', () => {
  it('describes a portion with and without a unit', () => {
    expect(formatPortion(CHEESE_ENTRY)).toBe('2 slice (40 g)')
    expect(formatPortion({ ...CHEESE_ENTRY, unit: null, quantity: 150, amount: 150 })).toBe('150 g')
  })

  it('round-trips a time through the datetime-local input', () => {
    const local = toLocalInput('2026-12-07T07:30:00Z')
    expect(local).toMatch(/^2026-12-0\dT\d\d:30$/)
    expect(fromLocalInput(local)).toBe('2026-12-07T07:30:00.000Z')
  })
})
