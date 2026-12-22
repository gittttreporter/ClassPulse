import React, { useMemo } from 'react';
import { ShieldAlert } from 'lucide-react';
import type { Assignment, Classroom, Evaluation } from '../types/models';

export const AnalyticsView: React.FC<{
  classrooms: Classroom[];
  assignments: Assignment[];
  evaluations: Evaluation[];
  currentUid: string;
}> = ({ classrooms, assignments, evaluations, currentUid }) => {
  const ownEvaluations = useMemo(
    () => evaluations.filter((e) => e.teacherId === currentUid),
    [evaluations, currentUid]
  );
  const cohortSharedCount = useMemo(
    () => evaluations.filter((e) => e.teacherId !== currentUid).length,
    [evaluations, currentUid]
  );
  const homeworkWithAttachments = useMemo(
    () => assignments.filter((a) => a.attachments.length > 0).length,
    [assignments]
  );
  const evalsWithSamples = useMemo(
    () => ownEvaluations.filter((e) => Boolean(e.examSampleText?.trim()) || e.examSampleAttachments.length > 0).length,
    [ownEvaluations]
  );

  const bySubject = useMemo(() => {
    const map = new Map<string, { subject: string; hw: number; ev: number }>();
    for (const hw of assignments) {
      const entry = map.get(hw.subject) || { subject: hw.subject, hw: 0, ev: 0 };
      entry.hw += 1;
      map.set(hw.subject, entry);
    }
    for (const ev of ownEvaluations) {
      const entry = map.get(ev.subject) || { subject: ev.subject, hw: 0, ev: 0 };
      entry.ev += 1;
      map.set(ev.subject, entry);
    }
    return Array.from(map.values()).sort((a, b) => a.subject.localeCompare(b.subject));
  }, [assignments, ownEvaluations]);

  const maxLoad = Math.max(1, ...bySubject.map((s) => s.hw + s.ev));

  return (
    <div className="stack">
      <div className="card row" style={{ background: 'var(--primary-container)', borderColor: 'transparent' }}>
        <ShieldAlert size={20} color="var(--primary)" />
        <span className="small" style={{ color: 'var(--on-primary-container)', fontWeight: 600 }}>
          Privacy enforced: Individual student homework completion ticks are strictly private between students and linked
          parents—analytics focus on class workload, resources, and cohort scheduling.
        </span>
      </div>

      <div className="metrics-grid">
        <div className="metric-card">
          <div className="metric-value" style={{ color: 'var(--primary)' }}>{classrooms.length}</div>
          <div className="metric-label">Active Classrooms</div>
        </div>
        <div className="metric-card">
          <div className="metric-value" style={{ color: 'var(--secondary)' }}>
            {homeworkWithAttachments}/{assignments.length}
          </div>
          <div className="metric-label">Homework w/ Attachments</div>
        </div>
        <div className="metric-card">
          <div className="metric-value" style={{ color: 'var(--tertiary)' }}>
            {evalsWithSamples}/{ownEvaluations.length}
          </div>
          <div className="metric-label">Evaluations w/ Exam Samples</div>
        </div>
        <div className="metric-card">
          <div className="metric-value" style={{ color: 'var(--status-cohort)' }}>{cohortSharedCount}</div>
          <div className="metric-label">Other-Subject Cohort Exams</div>
        </div>
      </div>

      <div className="card stack">
        <div className="row-between">
          <h3>Subject Load Breakdown</h3>
          <div className="row small muted">
            <span className="pill pill-primary">Homework</span>
            <span className="pill pill-tertiary">Evaluations</span>
          </div>
        </div>

        {bySubject.length === 0 ? (
          <div className="empty-state">
            <span>Create homework or evaluations to visualize class workload across subjects.</span>
          </div>
        ) : (
          <div className="stack">
            {bySubject.map((item) => {
              const hwPct = Math.round((item.hw / maxLoad) * 100);
              const evPct = Math.round((item.ev / maxLoad) * 100);
              return (
                <div key={item.subject} className="chart-row">
                  <div className="row-between">
                    <strong className="small">{item.subject}</strong>
                    <span className="muted small">
                      {item.hw} homework • {item.ev} evaluations
                    </span>
                  </div>
                  <div className="bar-track" aria-label={`${item.subject}: ${item.hw} homework, ${item.ev} evaluations`}>
                    {item.hw > 0 && <div className="bar-hw" style={{ width: `${hwPct}%` }} />}
                    {item.ev > 0 && <div className="bar-ev" style={{ width: `${evPct}%` }} />}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};
