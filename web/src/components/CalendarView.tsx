import React, { useMemo, useState } from 'react';
import { Calendar as CalendarIcon, ChevronLeft, ChevronRight, FileText, Plus } from 'lucide-react';
import {
  EVALUATION_TYPE_META,
  formatShortDate,
  isSharedAcrossSubjects,
  type Evaluation,
  type UserRole,
} from '../types/models';

const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

function isSameDay(a: Date, b: Date): boolean {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

export const CalendarView: React.FC<{
  evaluations: Evaluation[];
  role: UserRole;
  currentUid: string;
  canCreate: boolean;
  onScheduleClick: () => void;
  onSelectEvaluation: (ev: Evaluation) => void;
}> = ({ evaluations, role, currentUid, canCreate, onScheduleClick, onSelectEvaluation }) => {
  const today = useMemo(() => new Date(), []);
  const [monthCursor, setMonthCursor] = useState(() => new Date(today.getFullYear(), today.getMonth(), 1));
  const [selectedDate, setSelectedDate] = useState<Date>(today);

  const calendarCells = useMemo(() => {
    const year = monthCursor.getFullYear();
    const month = monthCursor.getMonth();
    const firstWeekday = new Date(year, month, 1).getDay();
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const cells: { date: Date; inMonth: boolean }[] = [];

    for (let i = firstWeekday - 1; i >= 0; i--) {
      cells.push({ date: new Date(year, month, -i), inMonth: false });
    }
    for (let day = 1; day <= daysInMonth; day++) {
      cells.push({ date: new Date(year, month, day), inMonth: true });
    }
    while (cells.length % 7 !== 0) {
      const nextOffset = cells.length - firstWeekday - daysInMonth + 1;
      cells.push({ date: new Date(year, month + 1, nextOffset), inMonth: false });
    }
    return cells;
  }, [monthCursor]);

  const evalsForSelectedDay = useMemo(
    () => evaluations.filter((ev) => isSameDay(new Date(ev.scheduledDateMillis), selectedDate)),
    [evaluations, selectedDate]
  );

  const dotColorFor = (ev: Evaluation) => {
    if (role === 'teacher' && ev.teacherId !== currentUid) return 'var(--status-cohort)';
    return isSharedAcrossSubjects(ev.evaluationType) ? 'var(--tertiary)' : 'var(--primary)';
  };

  const renderCard = (ev: Evaluation) => {
    const isExternal = role === 'teacher' && ev.teacherId !== currentUid;
    const hasSample = Boolean(ev.examSampleText?.trim()) || ev.examSampleAttachments.length > 0;
    return (
      <button
        key={ev.id}
        type="button"
        className="card"
        style={{ width: '100%', textAlign: 'left', cursor: 'pointer', display: 'flex', flexDirection: 'column', gap: 8 }}
        onClick={() => onSelectEvaluation(ev)}
      >
        <div className="row-between">
          <div className="row" style={{ gap: 6 }}>
            <span className={`pill ${isSharedAcrossSubjects(ev.evaluationType) ? 'pill-tertiary' : 'pill-primary'}`}>
              {EVALUATION_TYPE_META[ev.evaluationType].label}
            </span>
            {isExternal && <span className="pill pill-cohort">Other Subject • Cohort</span>}
          </div>
          <span className="muted small">{formatShortDate(ev.scheduledDateMillis)}</span>
        </div>
        <strong style={{ fontSize: '1rem' }}>{ev.title}</strong>
        <span className="muted small">
          {ev.subject} • {ev.teacherName} • {ev.durationMinutes} min
        </span>
        {hasSample && (
          <span className="pill pill-secondary" style={{ alignSelf: 'flex-start' }}>
            <FileText size={13} />
            Exam Sample Included
          </span>
        )}
      </button>
    );
  };

  return (
    <div className="stack">
      <div className="row-between">
        <div>
          <p className="muted" style={{ margin: 0 }}>
            {role === 'teacher'
              ? 'Your evaluations plus Exams & Projects from other subjects in your shared cohorts.'
              : 'Quizzes, exams, projects, labs, and exam samples for your enrolled classes.'}
          </p>
        </div>
        {role === 'teacher' && (
          <button type="button" className="btn btn-primary" onClick={onScheduleClick} disabled={!canCreate}>
            <Plus size={18} />
            Schedule Evaluation
          </button>
        )}
      </div>

      <div className="calendar-layout">
        <div className="card">
          <div className="row-between">
            <h3>
              {monthCursor.toLocaleDateString(undefined, { month: 'long', year: 'numeric' })}
            </h3>
            <div className="row" style={{ gap: 6 }}>
              <button
                type="button"
                className="icon-btn"
                onClick={() => setMonthCursor(new Date(monthCursor.getFullYear(), monthCursor.getMonth() - 1, 1))}
                aria-label="Previous month"
              >
                <ChevronLeft size={18} />
              </button>
              <button
                type="button"
                className="btn btn-tonal btn-sm"
                onClick={() => {
                  setMonthCursor(new Date(today.getFullYear(), today.getMonth(), 1));
                  setSelectedDate(today);
                }}
              >
                Today
              </button>
              <button
                type="button"
                className="icon-btn"
                onClick={() => setMonthCursor(new Date(monthCursor.getFullYear(), monthCursor.getMonth() + 1, 1))}
                aria-label="Next month"
              >
                <ChevronRight size={18} />
              </button>
            </div>
          </div>

          <div className="calendar-grid">
            {WEEKDAYS.map((day) => (
              <div key={day} className="calendar-weekday">
                {day}
              </div>
            ))}
            {calendarCells.map((cell) => {
              const dayEvals = evaluations.filter((ev) => isSameDay(new Date(ev.scheduledDateMillis), cell.date));
              const selected = isSameDay(cell.date, selectedDate);
              const isToday = isSameDay(cell.date, today);
              return (
                <button
                  key={cell.date.toISOString()}
                  type="button"
                  className={`calendar-day ${cell.inMonth ? '' : 'outside'} ${isToday ? 'today' : ''} ${selected ? 'selected' : ''}`}
                  onClick={() => setSelectedDate(cell.date)}
                >
                  <span>{cell.date.getDate()}</span>
                  <div className="day-dots">
                    {dayEvals.slice(0, 4).map((ev) => (
                      <span
                        key={ev.id}
                        className="day-dot"
                        style={{ backgroundColor: selected ? 'var(--on-primary)' : dotColorFor(ev) }}
                      />
                    ))}
                  </div>
                </button>
              );
            })}
          </div>
        </div>

        <div className="stack">
          <h3>{selectedDate.toLocaleDateString(undefined, { weekday: 'long', month: 'short', day: 'numeric' })}</h3>
          {evalsForSelectedDay.length === 0 ? (
            <div className="card empty-state">
              <CalendarIcon size={28} />
              <span>No evaluations on this date.</span>
            </div>
          ) : (
            evalsForSelectedDay.map(renderCard)
          )}
        </div>
      </div>

      {evaluations.length > 0 && (
        <div className="stack">
          <h3>All Upcoming Schedule</h3>
          <div className="cards-grid">{evaluations.map(renderCard)}</div>
        </div>
      )}
    </div>
  );
};
