import React, { useState } from 'react';
import { FileText, Plus, Trash2, X } from 'lucide-react';
import {
  AttachmentCodec,
  EVALUATION_TYPE_META,
  formatDateTime,
  isSafeHttpUrl,
  type Classroom,
  type Evaluation,
  type EvaluationType,
} from '../types/models';
import { AttachmentChips } from './AttachmentChips';

const ModalShell: React.FC<{ title: string; onClose: () => void; children: React.ReactNode }> = ({
  title,
  onClose,
  children,
}) => (
  <div className="modal-backdrop" onClick={onClose} role="dialog" aria-modal="true" aria-label={title}>
    <div className="modal" onClick={(e) => e.stopPropagation()}>
      <div className="row-between">
        <h2>{title}</h2>
        <button type="button" className="icon-btn" onClick={onClose} aria-label="Close modal">
          <X size={18} />
        </button>
      </div>
      {children}
    </div>
  </div>
);

export const CreateClassroomModal: React.FC<{
  onClose: () => void;
  onCreate: (input: { name: string; subject: string; section: string; cohortGroup: string }) => Promise<boolean>;
}> = ({ onClose, onCreate }) => {
  const [name, setName] = useState('');
  const [subject, setSubject] = useState('');
  const [section, setSection] = useState('');
  const [cohortGroup, setCohortGroup] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    const ok = await onCreate({ name, subject, section, cohortGroup });
    setBusy(false);
    if (ok) onClose();
  };

  return (
    <ModalShell title="Create Classroom" onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <div className="field">
          <label htmlFor="cls-name">Classroom Name</label>
          <input id="cls-name" className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Algebra II" required />
        </div>
        <div className="field">
          <label htmlFor="cls-subject">Subject</label>
          <input id="cls-subject" className="input" value={subject} onChange={(e) => setSubject(e.target.value)} placeholder="e.g. Mathematics" required />
        </div>
        <div className="field">
          <label htmlFor="cls-section">Section (optional)</label>
          <input id="cls-section" className="input" value={section} onChange={(e) => setSection(e.target.value)} placeholder="e.g. Period 2" />
        </div>
        <div className="field">
          <label htmlFor="cls-cohort">Shared Class Cohort (for cross-subject exam calendar)</label>
          <input
            id="cls-cohort"
            className="input"
            value={cohortGroup}
            onChange={(e) => setCohortGroup(e.target.value)}
            placeholder="e.g. Grade 10A"
          />
          <span className="muted small">
            Teachers using the same cohort label automatically see each other’s Exams and Projects.
          </span>
        </div>
        <div className="row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-tonal" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={busy || !name.trim() || !subject.trim()}>
            {busy ? 'Creating...' : 'Create Class'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const JoinClassroomModal: React.FC<{
  onClose: () => void;
  onJoin: (code: string) => Promise<boolean>;
}> = ({ onClose, onJoin }) => {
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    const ok = await onJoin(code);
    setBusy(false);
    if (ok) onClose();
  };

  return (
    <ModalShell title="Join Class by Code" onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <div className="field">
          <label htmlFor="join-code">Class Join Code</label>
          <input
            id="join-code"
            className="input mono"
            value={code}
            onChange={(e) => setCode(e.target.value.toUpperCase())}
            placeholder="e.g. MAT4X9K"
            required
          />
        </div>
        <div className="row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-tonal" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={busy || code.trim().length < 4}>
            {busy ? 'Joining...' : 'Join Class'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const LinkStudentModal: React.FC<{
  onClose: () => void;
  onLink: (code: string) => Promise<boolean>;
}> = ({ onClose, onLink }) => {
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    const ok = await onLink(code);
    setBusy(false);
    if (ok) onClose();
  };

  return (
    <ModalShell title="Link Child Account" onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <p className="muted small" style={{ margin: 0 }}>
          Ask your child to share the 8-character Parent Link Code shown on their ClassPulse dashboard (Android or Web).
        </p>
        <div className="field">
          <label htmlFor="student-link-code">Student Link Code</label>
          <input
            id="student-link-code"
            className="input mono"
            value={code}
            onChange={(e) => setCode(e.target.value.toUpperCase())}
            placeholder="e.g. STU9K2M4"
            required
          />
        </div>
        <div className="row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-tonal" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={busy || code.trim().length < 4}>
            {busy ? 'Linking...' : 'Link Student'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

function defaultDateTimeInput(hoursAhead: number): string {
  const d = new Date(Date.now() + hoursAhead * 3600 * 1000);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export const CreateHomeworkModal: React.FC<{
  classrooms: Classroom[];
  onClose: () => void;
  onCreate: (
    classroom: Classroom,
    input: { title: string; description: string; attachments: string[]; dueDateMillis: number }
  ) => Promise<boolean>;
}> = ({ classrooms, onClose, onCreate }) => {
  const [classroomId, setClassroomId] = useState(classrooms[0]?.id || '');
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [dueInput, setDueInput] = useState(() => defaultDateTimeInput(48));
  const [attTitle, setAttTitle] = useState('');
  const [attUrl, setAttUrl] = useState('');
  const [attError, setAttError] = useState('');
  const [attachments, setAttachments] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);

  const addAttachment = () => {
    setAttError('');
    if (attachments.length >= 10) {
      setAttError('Maximum of 10 attachments per assignment.');
      return;
    }
    if (!isSafeHttpUrl(attUrl)) {
      setAttError('Enter a valid http:// or https:// link so both Android and Web users can open it.');
      return;
    }
    setAttachments((prev) => [...prev, AttachmentCodec.encode(attTitle, attUrl)]);
    setAttTitle('');
    setAttUrl('');
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const room = classrooms.find((c) => c.id === classroomId);
    if (!room) return;
    setBusy(true);
    const ok = await onCreate(room, {
      title,
      description,
      attachments,
      dueDateMillis: new Date(dueInput).getTime(),
    });
    setBusy(false);
    if (ok) onClose();
  };

  return (
    <ModalShell title="Assign Homework" onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <div className="field">
          <label htmlFor="hw-cls">Classroom</label>
          <select id="hw-cls" className="select" value={classroomId} onChange={(e) => setClassroomId(e.target.value)}>
            {classrooms.map((room) => (
              <option key={room.id} value={room.id}>
                {room.name} ({room.subject})
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="hw-title">Homework Title</label>
          <input id="hw-title" className="input" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={120} required />
        </div>
        <div className="field">
          <label htmlFor="hw-desc">Instructions</label>
          <textarea id="hw-desc" className="textarea" value={description} onChange={(e) => setDescription(e.target.value)} maxLength={2000} />
        </div>
        <div className="field">
          <label htmlFor="hw-due">Due Date & Time</label>
          <input id="hw-due" type="datetime-local" className="input" value={dueInput} onChange={(e) => setDueInput(e.target.value)} required />
        </div>

        <div className="field">
          <label>Attachments ({attachments.length}/10)</label>
          <div className="row" style={{ flexWrap: 'nowrap' }}>
            <input className="input" style={{ flex: 0.8 }} value={attTitle} onChange={(e) => setAttTitle(e.target.value)} placeholder="Label (e.g. Worksheet)" />
            <input className="input" style={{ flex: 1.2 }} value={attUrl} onChange={(e) => setAttUrl(e.target.value)} placeholder="https://..." />
            <button type="button" className="btn btn-tonal" onClick={addAttachment} aria-label="Add attachment">
              <Plus size={18} />
            </button>
          </div>
          {attError && <span className="error-text">{attError}</span>}
          {attachments.length > 0 && (
            <div className="stack" style={{ gap: 6, marginTop: 6 }}>
              {attachments.map((raw, idx) => {
                const decoded = AttachmentCodec.decode(raw);
                return (
                  <div key={`${raw}_${idx}`} className="row-between" style={{ padding: '6px 10px', borderRadius: 10, background: 'var(--surface-elevated)' }}>
                    <span className="small" style={{ fontWeight: 600 }}>{decoded.title}</span>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32 }}
                      onClick={() => setAttachments((prev) => prev.filter((_, i) => i !== idx))}
                      aria-label="Remove attachment"
                    >
                      <Trash2 size={14} />
                    </button>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        <div className="row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-tonal" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={busy || !title.trim() || !classroomId}>
            {busy ? 'Publishing...' : 'Publish Homework'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const CreateEvaluationModal: React.FC<{
  classrooms: Classroom[];
  onClose: () => void;
  onCreate: (
    classroom: Classroom,
    input: {
      title: string;
      evaluationType: EvaluationType;
      notes: string;
      examSampleText: string;
      examSampleAttachments: string[];
      scheduledDateMillis: number;
      durationMinutes: number;
    }
  ) => Promise<boolean>;
}> = ({ classrooms, onClose, onCreate }) => {
  const [classroomId, setClassroomId] = useState(classrooms[0]?.id || '');
  const [title, setTitle] = useState('');
  const [evaluationType, setEvaluationType] = useState<EvaluationType>('exam');
  const [notes, setNotes] = useState('');
  const [sampleText, setSampleText] = useState('');
  const [sampleTitle, setSampleTitle] = useState('');
  const [sampleUrl, setSampleUrl] = useState('');
  const [sampleError, setSampleError] = useState('');
  const [sampleAttachments, setSampleAttachments] = useState<string[]>([]);
  const [scheduledInput, setScheduledInput] = useState(() => defaultDateTimeInput(72));
  const [durationMinutes, setDurationMinutes] = useState(60);
  const [busy, setBusy] = useState(false);

  const addSampleLink = () => {
    setSampleError('');
    if (sampleAttachments.length >= 10) {
      setSampleError('Maximum of 10 sample attachments.');
      return;
    }
    if (!isSafeHttpUrl(sampleUrl)) {
      setSampleError('Enter a valid http:// or https:// link.');
      return;
    }
    setSampleAttachments((prev) => [...prev, AttachmentCodec.encode(sampleTitle, sampleUrl)]);
    setSampleTitle('');
    setSampleUrl('');
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const room = classrooms.find((c) => c.id === classroomId);
    if (!room) return;
    setBusy(true);
    const ok = await onCreate(room, {
      title,
      evaluationType,
      notes,
      examSampleText: sampleText,
      examSampleAttachments: sampleAttachments,
      scheduledDateMillis: new Date(scheduledInput).getTime(),
      durationMinutes,
    });
    setBusy(false);
    if (ok) onClose();
  };

  return (
    <ModalShell title="Schedule Evaluation" onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <div className="field">
          <label htmlFor="ev-cls">Classroom</label>
          <select id="ev-cls" className="select" value={classroomId} onChange={(e) => setClassroomId(e.target.value)}>
            {classrooms.map((room) => (
              <option key={room.id} value={room.id}>
                {room.name} ({room.subject})
              </option>
            ))}
          </select>
        </div>

        <div className="row">
          <div className="field" style={{ flex: 1, minWidth: 150 }}>
            <label htmlFor="ev-type">Evaluation Type</label>
            <select id="ev-type" className="select" value={evaluationType} onChange={(e) => setEvaluationType(e.target.value as EvaluationType)}>
              {(Object.keys(EVALUATION_TYPE_META) as EvaluationType[]).map((type) => (
                <option key={type} value={type}>
                  {EVALUATION_TYPE_META[type].label}
                </option>
              ))}
            </select>
          </div>
          <div className="field" style={{ flex: 1, minWidth: 140 }}>
            <label htmlFor="ev-dur">Duration (min)</label>
            <input
              id="ev-dur"
              type="number"
              min={5}
              max={480}
              className="input"
              value={durationMinutes}
              onChange={(e) => setDurationMinutes(Number(e.target.value))}
            />
          </div>
        </div>

        {(evaluationType === 'exam' || evaluationType === 'project') && (
          <p className="pill pill-cohort" style={{ alignSelf: 'flex-start' }}>
            Shared automatically with other teachers in this class cohort
          </p>
        )}

        <div className="field">
          <label htmlFor="ev-title">Title</label>
          <input id="ev-title" className="input" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={120} required />
        </div>
        <div className="field">
          <label htmlFor="ev-date">Scheduled Date & Time</label>
          <input id="ev-date" type="datetime-local" className="input" value={scheduledInput} onChange={(e) => setScheduledInput(e.target.value)} required />
        </div>
        <div className="field">
          <label htmlFor="ev-notes">Topics & Notes</label>
          <textarea id="ev-notes" className="textarea" value={notes} onChange={(e) => setNotes(e.target.value)} maxLength={1000} />
        </div>

        <div className="field">
          <label htmlFor="ev-sample">Exam Sample / Study Guide (optional)</label>
          <textarea
            id="ev-sample"
            className="textarea"
            value={sampleText}
            onChange={(e) => setSampleText(e.target.value)}
            placeholder="Sample questions, format, or study tips..."
            maxLength={3000}
          />
          <div className="row" style={{ flexWrap: 'nowrap' }}>
            <input className="input" style={{ flex: 0.8 }} value={sampleTitle} onChange={(e) => setSampleTitle(e.target.value)} placeholder="Sample Label" />
            <input className="input" style={{ flex: 1.2 }} value={sampleUrl} onChange={(e) => setSampleUrl(e.target.value)} placeholder="https://..." />
            <button type="button" className="btn btn-tonal" onClick={addSampleLink} aria-label="Add sample link">
              <Plus size={18} />
            </button>
          </div>
          {sampleError && <span className="error-text">{sampleError}</span>}
          {sampleAttachments.length > 0 && <AttachmentChips rawAttachments={sampleAttachments} />}
        </div>

        <div className="row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-tonal" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={busy || !title.trim() || !classroomId}>
            {busy ? 'Saving...' : 'Schedule Evaluation'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const EvaluationDetailModal: React.FC<{
  evaluation: Evaluation;
  isExternalSubject: boolean;
  canDelete: boolean;
  onDelete: () => Promise<void>;
  onClose: () => void;
}> = ({ evaluation, isExternalSubject, canDelete, onDelete, onClose }) => {
  const hasSample =
    Boolean(evaluation.examSampleText?.trim()) || evaluation.examSampleAttachments.length > 0;

  return (
    <ModalShell title={evaluation.title} onClose={onClose}>
      <div className="row">
        <span className={`pill ${evaluation.evaluationType === 'exam' || evaluation.evaluationType === 'project' ? 'pill-tertiary' : 'pill-primary'}`}>
          {EVALUATION_TYPE_META[evaluation.evaluationType].label}
        </span>
        {isExternalSubject && <span className="pill pill-cohort">Other Subject • Cohort</span>}
      </div>

      <div className="stack" style={{ gap: 6 }}>
        <strong>{evaluation.subject} • {evaluation.classroomName}</strong>
        <span className="muted small">Teacher: {evaluation.teacherName}</span>
        <span className="muted small">
          {formatDateTime(evaluation.scheduledDateMillis)} • {evaluation.durationMinutes} min
        </span>
      </div>

      {evaluation.notes && (
        <div className="card" style={{ padding: 14, boxShadow: 'none', background: 'var(--surface-elevated)' }}>
          <strong className="small" style={{ display: 'block', marginBottom: 4 }}>Preparation Notes</strong>
          <p style={{ margin: 0, whiteSpace: 'pre-wrap', lineHeight: 1.5 }}>{evaluation.notes}</p>
        </div>
      )}

      {hasSample && (
        <div className="card" style={{ padding: 14, boxShadow: 'none', borderColor: 'var(--secondary)' }}>
          <div className="row" style={{ marginBottom: 8 }}>
            <FileText size={16} color="var(--secondary)" />
            <strong style={{ color: 'var(--secondary)' }}>Exam Sample & Study Guide</strong>
          </div>
          {evaluation.examSampleText && (
            <p style={{ margin: '0 0 10px', whiteSpace: 'pre-wrap', lineHeight: 1.5 }}>
              {evaluation.examSampleText}
            </p>
          )}
          <AttachmentChips rawAttachments={evaluation.examSampleAttachments} />
        </div>
      )}

      <div className="row-between">
        {canDelete ? (
          <button
            type="button"
            className="btn btn-danger btn-sm"
            onClick={async () => {
              await onDelete();
              onClose();
            }}
          >
            <Trash2 size={15} />
            Delete
          </button>
        ) : (
          <span />
        )}
        <button type="button" className="btn btn-primary btn-sm" onClick={onClose}>Done</button>
      </div>
    </ModalShell>
  );
};
