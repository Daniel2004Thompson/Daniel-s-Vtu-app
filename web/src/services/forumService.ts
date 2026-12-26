import { gatewayRequest, getValidAccessToken, GatewayResponse } from '../lib/supabaseGateway';
import { ForumPost, ForumReply, ForumReport } from '../types/forum';

export type ForumResult<T> = { ok: true; data: T } | { ok: false; error: string };

function formatDbError(res: GatewayResponse<unknown>, fallback: string): string {
  const data = (res.data || null) as Record<string, unknown> | null;
  const msg =
    (typeof data?.message === 'string' && data.message) ||
    (typeof data?.error === 'string' && data.error) ||
    (typeof data?.details === 'string' && data.details) ||
    '';
  const hint = typeof data?.hint === 'string' ? data.hint : '';
  const code = typeof data?.code === 'string' ? data.code : '';

  if (res.status === 401 && !msg) return 'Your session has expired. Please sign in again.';
  if (res.status === 403) return msg ? `Not allowed: ${msg}` : 'You do not have permission for this action.';
  if (code === '42P01' || code === 'PGRST205') return `Forum table is missing in the database: ${msg || fallback}`;
  if (code === 'PGRST204') return `Database column mismatch: ${msg || fallback}`;
  if (code === '23505') return 'You have already completed this action.';
  if (code === '42501') return msg ? `Permission denied: ${msg}` : 'Permission denied by database rules.';
  if (msg && hint) return `${msg} (${hint})`;
  if (msg) return msg;
  if (res.rawText && res.rawText.length < 220) return res.rawText.trim();
  return `${fallback} (HTTP ${res.status})`;
}

function extractNotNullColumn(res: GatewayResponse<unknown>): string | null {
  const data = (res.data || null) as Record<string, unknown> | null;
  if (data?.code !== '23502' || typeof data?.message !== 'string') return null;
  const m = data.message.match(/column "([^"]+)"/);
  return m?.[1] || null;
}

function pickAvatarUrl(row: Record<string, unknown>): string | undefined {
  const raw =
    (typeof row.author_avatar_url === 'string' && row.author_avatar_url.trim()) ||
    (typeof row.avatar_url === 'string' && row.avatar_url.trim()) ||
    '';
  return raw || undefined;
}

function mapPost(
  row: Record<string, unknown>,
  likeCounts: Record<string, number> = {},
  replyCounts: Record<string, number> = {},
  myLikes: Set<string> = new Set()
): ForumPost {
  const id = String(row.id || '');
  const rawAuthor = typeof row.author_name === 'string' ? row.author_name.trim() : '';
  const isPinned = row.is_pinned === true || row.pinned === true;
  const dbLikes = typeof row.likes_count === 'number' ? row.likes_count : typeof row.like_count === 'number' ? row.like_count : 0;
  const dbReplies = typeof row.replies_count === 'number' ? row.replies_count : typeof row.reply_count === 'number' ? row.reply_count : 0;

  return {
    id,
    userId: String(row.user_id || row.author_id || ''),
    authorName: rawAuthor || 'Member',
    authorAvatarUrl: pickAvatarUrl(row),
    title: String(row.title || ''),
    body: String(row.body ?? row.content ?? ''),
    category: String(row.category || 'General'),
    isPinned,
    likesCount: likeCounts[id] ?? dbLikes,
    repliesCount: replyCounts[id] ?? dbReplies,
    isLikedByMe: myLikes.has(id),
    createdAt: String(row.created_at || ''),
    updatedAt: String(row.updated_at || ''),
  };
}

function mapReply(row: Record<string, unknown>): ForumReply {
  const rawAuthor = typeof row.author_name === 'string' ? row.author_name.trim() : '';
  return {
    id: String(row.id || ''),
    postId: String(row.post_id || ''),
    userId: String(row.user_id || row.author_id || ''),
    authorName: rawAuthor || 'Member',
    authorAvatarUrl: pickAvatarUrl(row),
    body: String(row.body ?? row.content ?? ''),
    createdAt: String(row.created_at || ''),
    updatedAt: String(row.updated_at || ''),
  };
}

async function requireToken(): Promise<string | null> {
  return await getValidAccessToken();
}

export async function checkForumAdmin(userId: string): Promise<ForumResult<boolean>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to access the Community Forum.' };
  if (!userId) return { ok: true, data: false };

  const res = await gatewayRequest<Record<string, unknown>[]>(
    `/rest/v1/forum_admins?user_id=eq.${encodeURIComponent(userId)}&select=*&limit=1`,
    { method: 'GET', accessTokenOverride: token }
  );
  if (res.ok && Array.isArray(res.data)) {
    return { ok: true, data: res.data.length > 0 };
  }
  if (res.status === 403) return { ok: true, data: false };
  return { ok: false, error: formatDbError(res, 'Could not verify admin status') };
}

export async function fetchForumPosts(
  currentUserId: string,
  category?: string
): Promise<ForumResult<ForumPost[]>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to access the Community Forum.' };

  const catFilter = category && category !== 'All' ? `&category=eq.${encodeURIComponent(category)}` : '';
  let res = await gatewayRequest<Record<string, unknown>[]>(
    `/rest/v1/forum_posts?select=*${catFilter}&order=is_pinned.desc,created_at.desc`,
    { method: 'GET', accessTokenOverride: token }
  );
  if (!res.ok && res.status === 400 && /is_pinned/i.test(res.rawText)) {
    res = await gatewayRequest<Record<string, unknown>[]>(
      `/rest/v1/forum_posts?select=*${catFilter}&order=created_at.desc`,
      { method: 'GET', accessTokenOverride: token }
    );
  }
  if (!res.ok || !Array.isArray(res.data)) {
    return { ok: false, error: formatDbError(res, 'Failed to load forum topics') };
  }

  const likeCounts: Record<string, number> = {};
  const myLikes = new Set<string>();
  const likesRes = await gatewayRequest<Record<string, unknown>[]>(
    '/rest/v1/forum_likes?select=post_id,user_id',
    { method: 'GET', accessTokenOverride: token }
  ).catch(() => null);
  if (likesRes?.ok && Array.isArray(likesRes.data)) {
    for (const row of likesRes.data) {
      const pid = String(row.post_id || '');
      if (!pid) continue;
      likeCounts[pid] = (likeCounts[pid] || 0) + 1;
      if (currentUserId && String(row.user_id || '') === currentUserId) {
        myLikes.add(pid);
      }
    }
  }

  const replyCounts: Record<string, number> = {};
  const repliesRes = await gatewayRequest<Record<string, unknown>[]>(
    '/rest/v1/forum_replies?select=post_id',
    { method: 'GET', accessTokenOverride: token }
  ).catch(() => null);
  if (repliesRes?.ok && Array.isArray(repliesRes.data)) {
    for (const row of repliesRes.data) {
      const pid = String(row.post_id || '');
      if (!pid) continue;
      replyCounts[pid] = (replyCounts[pid] || 0) + 1;
    }
  }

  const posts = res.data.map((r) => mapPost(r, likeCounts, replyCounts, myLikes));
  posts.sort((a, b) => {
    if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1;
    return b.createdAt.localeCompare(a.createdAt);
  });
  return { ok: true, data: posts };
}

export async function createForumPost(params: {
  title: string;
  body: string;
  category: string;
  currentUserId: string;
}): Promise<ForumResult<ForumPost>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to create a topic.' };

  // Never send author_name — the database sets the author!
  const payload: Record<string, unknown> = {
    title: params.title.trim(),
    body: params.body.trim(),
    category: params.category,
  };
  let res = await gatewayRequest<Record<string, unknown>[]>('/rest/v1/forum_posts', {
    method: 'POST',
    headers: { Prefer: 'return=representation' },
    body: payload,
    accessTokenOverride: token,
  });
  const missingCol = extractNotNullColumn(res);
  if (!res.ok && res.status === 400 && (missingCol === 'user_id' || missingCol === 'author_id') && params.currentUserId) {
    payload[missingCol] = params.currentUserId;
    res = await gatewayRequest<Record<string, unknown>[]>('/rest/v1/forum_posts', {
      method: 'POST',
      headers: { Prefer: 'return=representation' },
      body: payload,
      accessTokenOverride: token,
    });
  }
  if (!res.ok || !Array.isArray(res.data) || !res.data[0]) {
    return { ok: false, error: formatDbError(res, 'Failed to create topic') };
  }
  return { ok: true, data: mapPost(res.data[0]) };
}

export async function updateForumPost(params: {
  postId: string;
  title: string;
  body: string;
  category: string;
}): Promise<ForumResult<ForumPost>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to edit this topic.' };

  // Never send author_name
  const res = await gatewayRequest<Record<string, unknown>[]>(
    `/rest/v1/forum_posts?id=eq.${encodeURIComponent(params.postId)}`,
    {
      method: 'PATCH',
      headers: { Prefer: 'return=representation' },
      body: {
        title: params.title.trim(),
        body: params.body.trim(),
        category: params.category,
      },
      accessTokenOverride: token,
    }
  );
  if (!res.ok || !Array.isArray(res.data) || !res.data[0]) {
    return { ok: false, error: formatDbError(res, 'Failed to update topic') };
  }
  return { ok: true, data: mapPost(res.data[0]) };
}

export async function setForumPostPinned(postId: string, pinned: boolean): Promise<ForumResult<boolean>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in as an admin.' };

  const res = await gatewayRequest<Record<string, unknown>[]>(
    `/rest/v1/forum_posts?id=eq.${encodeURIComponent(postId)}`,
    {
      method: 'PATCH',
      headers: { Prefer: 'return=representation' },
      body: { is_pinned: pinned },
      accessTokenOverride: token,
    }
  );
  if (!res.ok || !Array.isArray(res.data) || res.data.length === 0) {
    return { ok: false, error: formatDbError(res, 'Failed to update pin status') };
  }
  return { ok: true, data: pinned };
}

export async function deleteForumPost(postId: string): Promise<ForumResult<null>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to delete this topic.' };

  const res = await gatewayRequest(`/rest/v1/forum_posts?id=eq.${encodeURIComponent(postId)}`, {
    method: 'DELETE',
    headers: { Prefer: 'return=representation' },
    accessTokenOverride: token,
  });
  if (!res.ok) return { ok: false, error: formatDbError(res, 'Failed to delete topic') };
  return { ok: true, data: null };
}

export async function fetchForumReplies(postId: string): Promise<ForumResult<ForumReply[]>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to view replies.' };

  const res = await gatewayRequest<Record<string, unknown>[]>(
    `/rest/v1/forum_replies?post_id=eq.${encodeURIComponent(postId)}&select=*&order=created_at.asc`,
    { method: 'GET', accessTokenOverride: token }
  );
  if (!res.ok || !Array.isArray(res.data)) {
    return { ok: false, error: formatDbError(res, 'Failed to load replies') };
  }
  return { ok: true, data: res.data.map(mapReply) };
}

export async function createForumReply(params: {
  postId: string;
  body: string;
  currentUserId: string;
}): Promise<ForumResult<ForumReply>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to reply.' };

  // Never send author_name — the database sets the author!
  const payload: Record<string, unknown> = {
    post_id: params.postId,
    body: params.body,
  };
  let res = await gatewayRequest<Record<string, unknown>[]>('/rest/v1/forum_replies', {
    method: 'POST',
    headers: { Prefer: 'return=representation' },
    body: payload,
    accessTokenOverride: token,
  });
  const missingCol = extractNotNullColumn(res);
  if (!res.ok && res.status === 400 && (missingCol === 'user_id' || missingCol === 'author_id') && params.currentUserId) {
    payload[missingCol] = params.currentUserId;
    res = await gatewayRequest<Record<string, unknown>[]>('/rest/v1/forum_replies', {
      method: 'POST',
      headers: { Prefer: 'return=representation' },
      body: payload,
      accessTokenOverride: token,
    });
  }
  if (!res.ok || !Array.isArray(res.data) || !res.data[0]) {
    return { ok: false, error: formatDbError(res, 'Failed to send reply') };
  }
  return { ok: true, data: mapReply(res.data[0]) };
}

export async function updateForumReply(replyId: string, body: string): Promise<ForumResult<ForumReply>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to edit this reply.' };

  // Never send author_name
  const res = await gatewayRequest<Record<string, unknown>[]>(
    `/rest/v1/forum_replies?id=eq.${encodeURIComponent(replyId)}`,
    {
      method: 'PATCH',
      headers: { Prefer: 'return=representation' },
      body: { body },
      accessTokenOverride: token,
    }
  );
  if (!res.ok || !Array.isArray(res.data) || !res.data[0]) {
    return { ok: false, error: formatDbError(res, 'Failed to update reply') };
  }
  return { ok: true, data: mapReply(res.data[0]) };
}

export async function deleteForumReply(replyId: string): Promise<ForumResult<null>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to delete this reply.' };

  const res = await gatewayRequest(`/rest/v1/forum_replies?id=eq.${encodeURIComponent(replyId)}`, {
    method: 'DELETE',
    headers: { Prefer: 'return=representation' },
    accessTokenOverride: token,
  });
  if (!res.ok) return { ok: false, error: formatDbError(res, 'Failed to delete reply') };
  return { ok: true, data: null };
}

export async function toggleForumLike(params: {
  postId: string;
  currentlyLiked: boolean;
  currentUserId: string;
}): Promise<ForumResult<boolean>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to like posts.' };

  if (params.currentlyLiked) {
    const res = await gatewayRequest(
      `/rest/v1/forum_likes?post_id=eq.${encodeURIComponent(params.postId)}&user_id=eq.${encodeURIComponent(params.currentUserId)}`,
      { method: 'DELETE', accessTokenOverride: token }
    );
    if (!res.ok) return { ok: false, error: formatDbError(res, 'Failed to remove like') };
    return { ok: true, data: false };
  }

  const res = await gatewayRequest('/rest/v1/forum_likes', {
    method: 'POST',
    headers: { Prefer: 'return=minimal' },
    body: { post_id: params.postId, user_id: params.currentUserId },
    accessTokenOverride: token,
  });
  if (res.ok || res.status === 409 || /23505/.test(res.rawText)) {
    return { ok: true, data: true };
  }
  return { ok: false, error: formatDbError(res, 'Failed to like post') };
}

export async function submitForumReport(params: {
  targetType: 'post' | 'reply';
  targetId: string;
  reason: string;
  currentUserId: string;
}): Promise<ForumResult<null>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in to submit a report.' };

  const payload: Record<string, unknown> = {
    target_type: params.targetType,
    target_id: params.targetId,
    reason: params.reason.trim(),
  };
  let res = await gatewayRequest('/rest/v1/forum_reports', {
    method: 'POST',
    headers: { Prefer: 'return=minimal' },
    body: payload,
    accessTokenOverride: token,
  });
  const missingCol = extractNotNullColumn(res);
  if (!res.ok && res.status === 400 && (missingCol === 'reporter_id' || missingCol === 'user_id') && params.currentUserId) {
    payload[missingCol] = params.currentUserId;
    res = await gatewayRequest('/rest/v1/forum_reports', {
      method: 'POST',
      headers: { Prefer: 'return=minimal' },
      body: payload,
      accessTokenOverride: token,
    });
  }
  if (!res.ok) return { ok: false, error: formatDbError(res, 'Failed to submit report') };
  return { ok: true, data: null };
}

export async function fetchForumReports(): Promise<ForumResult<ForumReport[]>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in as an admin.' };

  const res = await gatewayRequest<Record<string, unknown>[]>(
    '/rest/v1/forum_reports?select=*&order=created_at.desc',
    { method: 'GET', accessTokenOverride: token }
  );
  if (!res.ok || !Array.isArray(res.data)) {
    return { ok: false, error: formatDbError(res, 'Failed to load reports') };
  }
  return {
    ok: true,
    data: res.data.map((r) => ({
      id: String(r.id || ''),
      reporterId: String(r.reporter_id || r.user_id || ''),
      targetType: String(r.target_type || (r.reply_id ? 'reply' : 'post')),
      targetId: String(r.target_id || r.reply_id || r.post_id || ''),
      reason: String(r.reason || ''),
      status: String(r.status || 'open'),
      createdAt: String(r.created_at || ''),
    })),
  };
}

export async function updateForumReportStatus(reportId: string, status: string): Promise<ForumResult<null>> {
  const token = await requireToken();
  if (!token) return { ok: false, error: 'Please sign in as an admin.' };

  const res = await gatewayRequest(`/rest/v1/forum_reports?id=eq.${encodeURIComponent(reportId)}`, {
    method: 'PATCH',
    headers: { Prefer: 'return=representation' },
    body: { status },
    accessTokenOverride: token,
  });
  if (!res.ok) return { ok: false, error: formatDbError(res, 'Failed to update report status') };
  return { ok: true, data: null };
}

export async function fetchProfileAvatars(userIds: string[]): Promise<Record<string, string>> {
  const uniqueIds = Array.from(new Set(userIds.map((id) => id.trim()).filter(Boolean)));
  if (uniqueIds.length === 0) return {};
  const token = await requireToken();
  if (!token) return {};

  const inList = uniqueIds.map((id) => encodeURIComponent(id)).join(',');
  try {
    const res = await gatewayRequest<Record<string, unknown>[]>(
      `/rest/v1/profiles?select=id,avatar_url&id=in.(${inList})`,
      { method: 'GET', accessTokenOverride: token }
    );
    if (!res.ok || !Array.isArray(res.data)) return {};
    const out: Record<string, string> = {};
    for (const row of res.data) {
      const id = typeof row.id === 'string' ? row.id.trim() : '';
      const url = typeof row.avatar_url === 'string' ? row.avatar_url.trim() : '';
      if (id && url && /^https?:\/\//i.test(url)) {
        out[id] = url;
      }
    }
    return out;
  } catch {
    return {};
  }
}
