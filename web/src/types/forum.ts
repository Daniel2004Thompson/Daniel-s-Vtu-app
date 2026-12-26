export const FORUM_CATEGORIES = [
  'Announcements',
  'Integrations',
  'Troubleshooting',
  'General',
] as const;

export const FORUM_USER_CATEGORIES = [
  'Integrations',
  'Troubleshooting',
  'General',
] as const;

export type ForumCategory = (typeof FORUM_CATEGORIES)[number];

export const FORUM_LIMITS = {
  TITLE_MIN: 3,
  TITLE_MAX: 120,
  BODY_MIN: 5,
  BODY_MAX: 3000,
  REPLY_MIN: 1,
  REPLY_MAX: 3000,
  REPORT_REASON_MIN: 5,
  REPORT_REASON_MAX: 500,
  QUOTE_SNIPPET_MAX: 120,
} as const;

export interface ForumPost {
  id: string;
  userId: string;
  authorName: string;
  authorAvatarUrl?: string;
  title: string;
  body: string;
  category: string;
  isPinned: boolean;
  likesCount: number;
  repliesCount: number;
  isLikedByMe: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ForumReply {
  id: string;
  postId: string;
  userId: string;
  authorName: string;
  authorAvatarUrl?: string;
  body: string;
  createdAt: string;
  updatedAt: string;
}

export interface ForumReport {
  id: string;
  reporterId: string;
  targetType: 'post' | 'reply' | string;
  targetId: string;
  reason: string;
  status: string;
  createdAt: string;
}

export interface QuoteTarget {
  authorName: string;
  snippet: string;
}

export interface ParsedForumMessage {
  quoteAuthor: string | null;
  quoteText: string | null;
  messageBody: string;
}

export function buildQuotePrefix(quote: QuoteTarget): string {
  const safeAuthor = quote.authorName.replace(/\n/g, ' ').replace(/:/g, '').trim().slice(0, 40) || 'Member';
  const collapsed = quote.snippet.replace(/\s+/g, ' ').trim();
  const safeSnippet =
    collapsed.length > FORUM_LIMITS.QUOTE_SNIPPET_MAX
      ? `${collapsed.slice(0, FORUM_LIMITS.QUOTE_SNIPPET_MAX - 1).trimEnd()}…`
      : collapsed;
  return `> ${safeAuthor}: ${safeSnippet}\n\n`;
}

export function stripLeadingQuote(rawBody: string): string {
  const trimmed = rawBody.trimStart();
  if (!trimmed.startsWith('> ')) return rawBody.trim();
  const blankSplit = trimmed.indexOf('\n\n');
  if (blankSplit !== -1) {
    return trimmed.slice(blankSplit + 2).trim();
  }
  const singleNewline = trimmed.indexOf('\n');
  return singleNewline !== -1 ? trimmed.slice(singleNewline + 1).trim() : trimmed.slice(2).trim();
}

export function buildQuoteTarget(authorName: string, rawBody: string): QuoteTarget {
  const cleanText = stripLeadingQuote(rawBody).replace(/\s+/g, ' ').trim();
  const snippet =
    cleanText.length > FORUM_LIMITS.QUOTE_SNIPPET_MAX
      ? `${cleanText.slice(0, FORUM_LIMITS.QUOTE_SNIPPET_MAX - 1).trimEnd()}…`
      : cleanText;
  return {
    authorName: authorName.trim() || 'Member',
    snippet,
  };
}

export function composeReplyBody(quote: QuoteTarget | null, replyText: string): string {
  const cleanReply = replyText.trim();
  if (!quote) return cleanReply.slice(0, FORUM_LIMITS.REPLY_MAX);
  const prefix = buildQuotePrefix(quote);
  const maxReply = Math.max(1, FORUM_LIMITS.REPLY_MAX - prefix.length);
  return `${prefix}${cleanReply.slice(0, maxReply)}`;
}

export function parseQuotedMessage(rawBody: string): ParsedForumMessage {
  const normalized = rawBody.replace(/\r\n/g, '\n');
  if (!normalized.startsWith('> ')) {
    return { quoteAuthor: null, quoteText: null, messageBody: normalized };
  }
  const doubleIdx = normalized.indexOf('\n\n');
  const splitIdx = doubleIdx !== -1 ? doubleIdx : normalized.indexOf('\n');
  if (splitIdx === -1) {
    return { quoteAuthor: null, quoteText: null, messageBody: normalized };
  }
  const firstLine = normalized.slice(0, splitIdx).split('\n')[0]?.trim() || '';
  const bodyRest = normalized.slice(doubleIdx !== -1 ? splitIdx + 2 : splitIdx + 1).replace(/^\n+/, '');
  if (!bodyRest.trim()) {
    return { quoteAuthor: null, quoteText: null, messageBody: normalized };
  }
  const match = firstLine.match(/^>\s*([^:\n]{1,50}):\s*(.+)\s*$/);
  if (match) {
    return {
      quoteAuthor: match[1].trim(),
      quoteText: match[2].trim(),
      messageBody: bodyRest,
    };
  }
  return {
    quoteAuthor: null,
    quoteText: firstLine.replace(/^>\s*/, '').trim(),
    messageBody: bodyRest,
  };
}

export function formatForumTime(raw: string): string {
  if (!raw) return '';
  const ms = Date.parse(raw);
  if (Number.isNaN(ms)) return raw.slice(0, 16).replace('T', ' ');
  return new Date(ms).toLocaleString('en-NG', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}
