import React, { useEffect, useState } from 'react';
import { UserAvatar } from './UserAvatar';

const URL_REGEX = /\b((?:https?:\/\/|www\.)[^\s<>"'`]+)/gi;
const TRAILING_PUNCT_REGEX = /[.,;:!?)\]}>'"]+$/;

export function normalizeSafeHttpUrl(raw: string): { display: string; href: string } | null {
  const cleaned = raw.replace(TRAILING_PUNCT_REGEX, '').trim();
  if (!cleaned) return null;
  const candidate = /^www\./i.test(cleaned) ? `https://${cleaned}` : cleaned;
  try {
    const parsed = new URL(candidate);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return null;
    if (!parsed.hostname || !parsed.hostname.includes('.')) return null;
    return { display: cleaned, href: parsed.toString() };
  } catch {
    return null;
  }
}

interface ForumRichTextProps {
  text: string;
  className?: string;
}

export const ForumRichText: React.FC<ForumRichTextProps> = ({ text, className = '' }) => {
  const nodes: React.ReactNode[] = [];
  let lastIndex = 0;

  URL_REGEX.lastIndex = 0;
  let match: RegExpExecArray | null;
  while ((match = URL_REGEX.exec(text)) !== null) {
    const rawMatch = match[0];
    const start = match.index;
    if (start > lastIndex) {
      nodes.push(text.slice(lastIndex, start));
    }

    const strippedMatch = rawMatch.replace(TRAILING_PUNCT_REGEX, '');
    const trailing = rawMatch.slice(strippedMatch.length);
    const normalized = normalizeSafeHttpUrl(strippedMatch);

    if (normalized) {
      nodes.push(
        <a
          key={`${start}-${normalized.href}`}
          href={normalized.href}
          target="_blank"
          rel="noopener noreferrer"
          onClick={(e) => e.stopPropagation()}
          className="break-all font-medium text-[#00875A] underline decoration-[#00875A]/60 underline-offset-2 hover:text-[#005A3C] dark:text-[#00B074] dark:decoration-[#00B074]/60 dark:hover:text-emerald-300"
        >
          {normalized.display}
        </a>
      );
      if (trailing) nodes.push(trailing);
    } else {
      nodes.push(rawMatch);
    }
    lastIndex = start + rawMatch.length;
  }

  if (lastIndex < text.length) {
    nodes.push(text.slice(lastIndex));
  }

  return <span className={className}>{nodes}</span>;
};

const AVATAR_GRADIENTS = [
  'from-[#00B074] to-[#005A3C]',
  'from-[#0284C7] to-[#0369A1]',
  'from-[#7C3AED] to-[#5B21B6]',
  'from-[#D97706] to-[#B45309]',
  'from-[#E11D48] to-[#9F1239]',
  'from-[#0D9488] to-[#115E59]',
  'from-[#4F46E5] to-[#3730A3]',
];

function avatarGradientFor(key: string): string {
  let hash = 0;
  for (let i = 0; i < key.length; i++) {
    hash = (hash * 31 + key.charCodeAt(i)) | 0;
  }
  const idx = Math.abs(hash) % AVATAR_GRADIENTS.length;
  return AVATAR_GRADIENTS[idx];
}

function buildInitials(name?: string): string {
  const cleaned = (name || 'M').trim();
  if (!cleaned) return 'M';
  return cleaned
    .split(/\s+/)
    .filter(Boolean)
    .map((p) => p[0].toUpperCase())
    .slice(0, 2)
    .join('');
}

interface ForumMemberAvatarProps {
  userId?: string;
  authorName?: string;
  avatarUrl?: string;
  isCurrentUser?: boolean;
  sizeClass?: string;
  textClass?: string;
  className?: string;
}

export const ForumMemberAvatar: React.FC<ForumMemberAvatarProps> = ({
  userId,
  authorName,
  avatarUrl,
  isCurrentUser = false,
  sizeClass = 'h-8 w-8',
  textClass = 'text-xs',
  className = '',
}) => {
  const [imgError, setImgError] = useState(false);

  useEffect(() => {
    setImgError(false);
  }, [avatarUrl]);

  if (isCurrentUser) {
    return (
      <UserAvatar
        avatarUrl={avatarUrl}
        fullName={authorName}
        sizeClass={sizeClass}
        textClass={textClass}
        className={className}
      />
    );
  }

  const safeUrl = avatarUrl && /^https?:\/\//i.test(avatarUrl) ? avatarUrl : '';
  const gradient = avatarGradientFor(userId || authorName || 'member');

  return (
    <div
      className={`flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-gradient-to-br ${gradient} font-extrabold text-white ${sizeClass} ${textClass} ${className}`}
      title={authorName || 'Member'}
    >
      {safeUrl && !imgError ? (
        <img
          key={safeUrl}
          src={safeUrl}
          alt={authorName || 'Member profile'}
          onError={() => setImgError(true)}
          className="h-full w-full object-cover"
        />
      ) : (
        buildInitials(authorName)
      )}
    </div>
  );
};
