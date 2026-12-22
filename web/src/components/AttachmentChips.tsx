import React from 'react';
import { ExternalLink, Paperclip, Smartphone } from 'lucide-react';
import { AttachmentCodec } from '../types/models';

export const AttachmentChips: React.FC<{ rawAttachments: string[] }> = ({ rawAttachments }) => {
  const items = AttachmentCodec.decodeList(rawAttachments);
  if (items.length === 0) return null;

  return (
    <div className="row" style={{ gap: 8 }}>
      {items.map((item) =>
        item.isSafeWebLink ? (
          <a
            key={item.raw}
            href={item.uri}
            target="_blank"
            rel="noopener noreferrer"
            className="attachment-chip"
          >
            <ExternalLink size={14} />
            <span>{item.title}</span>
          </a>
        ) : item.isAndroidDeviceUri ? (
          <span
            key={item.raw}
            className="attachment-chip"
            title="Attached on an Android device as a local file"
          >
            <Smartphone size={14} />
            <span>{item.title} (Android file)</span>
          </span>
        ) : (
          <span key={item.raw} className="attachment-chip">
            <Paperclip size={14} />
            <span>{item.title}</span>
          </span>
        )
      )}
    </div>
  );
};
