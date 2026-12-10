import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import {
  addDays,
  formatDay,
  formatPortion,
  formatTime,
  fromLocalInput,
  isCalendarDate,
  toLocalInput,
  todayIn,
} from '../format.ts'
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

  it('shows no fill and no scale without a target', () => {
    const { container } = render(<ProgressBars nutrients={[nutrientLine('FAT', 40)]} />)

    expect(container.querySelector<HTMLElement>('.progress-fill')?.style.width).toBe('0%')
    expect(screen.getByText('no target')).toBeInTheDocument()
    const bar = screen.getByRole('progressbar', { name: 'Fat' })
    expect(bar).not.toHaveAttribute('aria-valuenow')
    expect(bar).toHaveAttribute('aria-valuetext', '40 g, no target')
  })

  it('keeps aria-valuenow within the scale when above the max', () => {
    render(<ProgressBars nutrients={[nutrientLine('SALT', 7.5, { max: 5, status: 'ABOVE_MAX' })]} />)

    const bar = screen.getByRole('progressbar', { name: 'Salt' })
    expect(bar).toHaveAttribute('aria-valuenow', '5')
    expect(bar).toHaveAttribute('aria-valuetext', '7.5 g, above limit')
  })

  it('treats a max of 0 as a real limit', () => {
    const { container } = render(
      <ProgressBars nutrients={[nutrientLine('SALT', 1, { max: 0, status: 'ABOVE_MAX' })]} />,
    )

    expect(container.querySelector<HTMLElement>('.progress-fill')?.style.width).toBe('100%')
    expect(screen.getByText('max 0 g')).toBeInTheDocument()
  })

  it('shows water in ml', () => {
    render(<ProgressBars nutrients={[nutrientLine('WATER', 1250, { min: 2000, status: 'BELOW_MIN' })]} />)

    expect(screen.getByText('min 2,000 ml')).toBeInTheDocument()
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

  it('shows and edits times in the given zone, in winter and in summer', () => {
    expect(formatTime('2026-12-07T07:30:00Z', 'Europe/Warsaw')).toBe('08:30')
    expect(toLocalInput('2026-12-07T07:30:00Z', 'Europe/Warsaw')).toBe('2026-12-07T08:30')
    expect(fromLocalInput('2026-12-07T08:30', 'Europe/Warsaw')).toBe('2026-12-07T07:30:00.000Z')

    expect(toLocalInput('2026-07-01T10:00:00Z', 'Europe/Warsaw')).toBe('2026-07-01T12:00')
    expect(fromLocalInput('2026-07-01T12:00', 'Europe/Warsaw')).toBe('2026-07-01T10:00:00.000Z')
  })

  it('crosses midnight and works in zones behind UTC', () => {
    expect(toLocalInput('2026-12-07T23:30:00Z', 'Europe/Warsaw')).toBe('2026-12-08T00:30')
    expect(fromLocalInput('2026-12-08T00:30', 'Europe/Warsaw')).toBe('2026-12-07T23:30:00.000Z')
    expect(fromLocalInput('2026-12-07T19:00', 'America/New_York')).toBe('2026-12-08T00:00:00.000Z')
    expect(formatTime('2026-12-08T00:00:00Z', 'America/New_York')).toBe('19:00')
  })

  it('formats a calendar date without shifting it', () => {
    expect(formatDay('2026-12-07')).toBe('Monday 7 December')
  })

  it('finds today in the configured zone, not the browser zone', () => {
    // 23:30 UTC on 7 December is already 8 December in Warsaw, still 7 December in New York.
    const instant = Date.parse('2026-12-07T23:30:00Z')
    expect(todayIn('Europe/Warsaw', instant)).toBe('2026-12-08')
    expect(todayIn('America/New_York', instant)).toBe('2026-12-07')
  })

  it('checks calendar dates', () => {
    expect(isCalendarDate('2026-12-07')).toBe(true)
    expect(isCalendarDate('2028-02-29')).toBe(true)
    expect(isCalendarDate('2026-02-29')).toBe(false)
    expect(isCalendarDate('2026-13-01')).toBe(false)
    expect(isCalendarDate('7.12.2026')).toBe(false)
  })

  it('adds days across months, years and summer time', () => {
    expect(addDays('2026-12-01', -1)).toBe('2026-11-30')
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
    expect(addDays('2026-03-29', 1)).toBe('2026-03-30')
  })
})
