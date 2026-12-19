import { useEffect, useMemo, useRef, useState } from 'react';
import { Calendar, ChevronLeft, ChevronRight } from 'lucide-react';

interface DatePickerProps {
  value: string; // YYYY-MM-DD
  onChange: (isoDate: string) => void;
  align?: 'left' | 'right';
}

const MONTHS_PL = [
  'Styczeń',
  'Luty',
  'Marzec',
  'Kwiecień',
  'Maj',
  'Czerwiec',
  'Lipiec',
  'Sierpień',
  'Wrzesień',
  'Październik',
  'Listopad',
  'Grudzień',
];

const MONTHS_SHORT_PL = [
  'sty',
  'lut',
  'mar',
  'kwi',
  'maj',
  'cze',
  'lip',
  'sie',
  'wrz',
  'paź',
  'lis',
  'gru',
];

const WEEKDAYS_PL = ['Pn', 'Wt', 'Śr', 'Cz', 'Pt', 'So', 'Nd'];

function toIsoDate(year: number, monthIndex: number, day: number): string {
  const m = String(monthIndex + 1).padStart(2, '0');
  const d = String(day).padStart(2, '0');
  return `${year}-${m}-${d}`;
}

function parseIsoDate(iso: string): { year: number; month: number; day: number } {
  const parts = iso.split('-').map(Number);
  if (parts.length === 3 && !parts.some(Number.isNaN)) {
    return { year: parts[0], month: parts[1] - 1, day: parts[2] };
  }
  const now = new Date();
  return { year: now.getFullYear(), month: now.getMonth(), day: now.getDate() };
}

function formatShortPolishDate(iso: string): string {
  const { year, month, day } = parseIsoDate(iso);
  return `${day} ${MONTHS_SHORT_PL[month] ?? ''} ${year}`;
}

function offsetIsoDate(daysOffset: number): string {
  const date = new Date();
  date.setDate(date.getDate() + daysOffset);
  return toIsoDate(date.getFullYear(), date.getMonth(), date.getDate());
}

export function DatePicker({ value, onChange, align = 'right' }: DatePickerProps) {
  const parsed = parseIsoDate(value);
  const [open, setOpen] = useState(false);
  const [viewYear, setViewYear] = useState(parsed.year);
  const [viewMonth, setViewMonth] = useState(parsed.month);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) {
      return;
    }
    function handleOutsideClick(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, [open]);

  const calendarDays = useMemo(() => {
    const firstDayOfMonth = new Date(viewYear, viewMonth, 1);
    const startWeekday = (firstDayOfMonth.getDay() + 6) % 7; // Monday = 0
    const daysInMonth = new Date(viewYear, viewMonth + 1, 0).getDate();
    const daysInPrevMonth = new Date(viewYear, viewMonth, 0).getDate();

    const cells: Array<{ iso: string; day: number; inMonth: boolean }> = [];

    for (let i = startWeekday - 1; i >= 0; i--) {
      const d = daysInPrevMonth - i;
      const prevDate = new Date(viewYear, viewMonth - 1, d);
      cells.push({
        iso: toIsoDate(prevDate.getFullYear(), prevDate.getMonth(), prevDate.getDate()),
        day: d,
        inMonth: false,
      });
    }

    for (let d = 1; d <= daysInMonth; d++) {
      cells.push({
        iso: toIsoDate(viewYear, viewMonth, d),
        day: d,
        inMonth: true,
      });
    }

    const remaining = 42 - cells.length;
    for (let d = 1; d <= remaining; d++) {
      const nextDate = new Date(viewYear, viewMonth + 1, d);
      cells.push({
        iso: toIsoDate(nextDate.getFullYear(), nextDate.getMonth(), nextDate.getDate()),
        day: d,
        inMonth: false,
      });
    }

    return cells;
  }, [viewYear, viewMonth]);

  const todayIso = offsetIsoDate(0);
  const tomorrowIso = offsetIsoDate(1);

  const handlePrevMonth = () => {
    if (viewMonth === 0) {
      setViewYear((y) => y - 1);
      setViewMonth(11);
    } else {
      setViewMonth((m) => m - 1);
    }
  };

  const handleNextMonth = () => {
    if (viewMonth === 11) {
      setViewYear((y) => y + 1);
      setViewMonth(0);
    } else {
      setViewMonth((m) => m + 1);
    }
  };

  const selectDate = (iso: string) => {
    const next = parseIsoDate(iso);
    setViewYear(next.year);
    setViewMonth(next.month);
    onChange(iso);
    setOpen(false);
  };

  return (
    <div className="vf-datepicker" ref={containerRef}>
      <button
        type="button"
        className="vf-date-trigger"
        aria-expanded={open}
        aria-haspopup="dialog"
        onClick={() => {
          if (!open) {
            setViewYear(parsed.year);
            setViewMonth(parsed.month);
          }
          setOpen((prev) => !prev);
        }}
      >
        <Calendar size={15} className="vf-date-icon" />
        <span className="tabular-nums">{formatShortPolishDate(value)}</span>
      </button>

      {open && (
        <div
          className="vf-datepicker-popover"
          data-align={align}
          role="dialog"
          aria-label="Wybierz datę"
        >
          <div className="vf-datepicker-presets">
            <button
              type="button"
              className="vf-preset-btn"
              data-active={value === todayIso}
              onClick={() => selectDate(todayIso)}
            >
              Dziś
            </button>
            <button
              type="button"
              className="vf-preset-btn"
              data-active={value === tomorrowIso}
              onClick={() => selectDate(tomorrowIso)}
            >
              Jutro
            </button>
          </div>

          <div className="vf-datepicker-header">
            <button
              type="button"
              className="vf-cal-nav-btn"
              onClick={handlePrevMonth}
              aria-label="Poprzedni miesiąc"
            >
              <ChevronLeft size={15} />
            </button>
            <span className="vf-cal-month">
              {MONTHS_PL[viewMonth]} {viewYear}
            </span>
            <button
              type="button"
              className="vf-cal-nav-btn"
              onClick={handleNextMonth}
              aria-label="Następny miesiąc"
            >
              <ChevronRight size={15} />
            </button>
          </div>

          <div className="vf-cal-weekdays">
            {WEEKDAYS_PL.map((day) => (
              <span key={day} className="vf-cal-weekday">
                {day}
              </span>
            ))}
          </div>

          <div className="vf-cal-grid">
            {calendarDays.map((cell) => (
              <button
                key={cell.iso}
                type="button"
                className="vf-cal-day tabular-nums"
                data-selected={cell.iso === value}
                data-today={cell.iso === todayIso}
                data-outside={!cell.inMonth}
                onClick={() => selectDate(cell.iso)}
              >
                {cell.day}
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
