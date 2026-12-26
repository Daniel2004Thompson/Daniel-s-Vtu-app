import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  CornerUpLeft,
  Flag,
  Heart,
  Megaphone,
  MessageSquare,
  Pencil,
  Pin,
  Plus,
  RefreshCw,
  Send,
  Trash2,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { ForumMemberAvatar, ForumRichText } from '../components/ForumRichText';
import {
  checkForumAdmin,
  createForumPost,
  createForumReply,
  deleteForumPost,
  deleteForumReply,
  fetchForumPosts,
  fetchForumReplies,
  fetchForumReports,
  fetchProfileAvatars,
  setForumPostPinned,
  submitForumReport,
  toggleForumLike,
  updateForumPost,
  updateForumReply,
  updateForumReportStatus,
} from '../services/forumService';
import {
  buildQuotePrefix,
  buildQuoteTarget,
  composeReplyBody,
  FORUM_CATEGORIES,
  FORUM_LIMITS,
  FORUM_USER_CATEGORIES,
  formatForumTime,
  ForumPost,
  ForumReply,
  ForumReport,
  parseQuotedMessage,
  QuoteTarget,
} from '../types/forum';

interface ContextMenuState {
  x: number;
  y: number;
  type: 'post' | 'reply';
  scope?: 'feed' | 'detail';
  post?: ForumPost;
  reply?: ForumReply;
}

function isQuickChatPost(post: ForumPost): boolean {
  const cleanTitle = post.title.trim().replace(/(\.\.\.|…)+$/, '').trim();
  const cleanBody = post.body.trim();
  if (cleanTitle.length < 3 || !cleanBody) return false;
  return cleanBody.startsWith(cleanTitle);
}

const CategoryBadge: React.FC<{ category: string }> = ({ category }) => {
  const cls =
    category === 'Announcements'
      ? 'bg-amber-100 text-amber-800 dark:bg-amber-950/60 dark:text-amber-300'
      : category === 'Integrations'
      ? 'bg-cyan-100 text-cyan-800 dark:bg-cyan-950/60 dark:text-cyan-300'
      : category === 'Troubleshooting'
      ? 'bg-red-100 text-red-700 dark:bg-red-950/60 dark:text-red-300'
      : 'bg-[#E8F8F2] text-[#005A3C] dark:bg-emerald-950/60 dark:text-emerald-300';
  return (
    <span className={`inline-flex items-center gap-1 rounded-md px-2 py-0.5 text-[10px] font-bold ${cls}`}>
      {category === 'Announcements' && <Megaphone className="h-3 w-3" />}
      {category}
    </span>
  );
};

export const CommunityForumPage: React.FC = () => {
  const { profile, isAuthenticated, showToast } = useApp();
  const userId = profile?.id || '';

  const [isAdmin, setIsAdmin] = useState(false);
  const [selectedCategory, setSelectedCategory] = useState<string>('All');
  const [posts, setPosts] = useState<ForumPost[]>([]);
  const [postsLoading, setPostsLoading] = useState(true);
  const [postsError, setPostsError] = useState<string | null>(null);

  const [activePost, setActivePost] = useState<ForumPost | null>(null);
  const [replies, setReplies] = useState<ForumReply[]>([]);
  const [repliesLoading, setRepliesLoading] = useState(false);
  const [repliesError, setRepliesError] = useState<string | null>(null);
  const [avatarUrls, setAvatarUrls] = useState<Record<string, string>>({});

  const [activeQuote, setActiveQuote] = useState<QuoteTarget | null>(null);
  const [messageInput, setMessageInput] = useState('');
  const [sendingReply, setSendingReply] = useState(false);
  const [replyError, setReplyError] = useState<string | null>(null);
  const detailInputRef = useRef<HTMLTextAreaElement | null>(null);

  // Feed-level inline chat composer & Reply target
  const [feedReplyTarget, setFeedReplyTarget] = useState<{ postId: string; quote: QuoteTarget } | null>(null);
  const [feedInput, setFeedInput] = useState('');
  const [feedSending, setFeedSending] = useState(false);
  const [feedError, setFeedError] = useState<string | null>(null);
  const [inlineReplies, setInlineReplies] = useState<Record<string, ForumReply[]>>({});
  const feedInputRef = useRef<HTMLTextAreaElement | null>(null);
  const longPressTimerRef = useRef<number | null>(null);

  const [contextMenu, setContextMenu] = useState<ContextMenuState | null>(null);

  // Create / Edit Topic Modal
  const [topicModalOpen, setTopicModalOpen] = useState(false);
  const [editingPost, setEditingPost] = useState<ForumPost | null>(null);
  const [topicTitle, setTopicTitle] = useState('');
  const [topicBody, setTopicBody] = useState('');
  const [topicCategory, setTopicCategory] = useState<string>('General');
  const [topicError, setTopicError] = useState<string | null>(null);
  const [savingTopic, setSavingTopic] = useState(false);

  // Edit Reply Modal
  const [editingReply, setEditingReply] = useState<ForumReply | null>(null);
  const [editReplyBody, setEditReplyBody] = useState('');
  const [editReplyError, setEditReplyError] = useState<string | null>(null);
  const [savingReplyEdit, setSavingReplyEdit] = useState(false);

  // Report Modal
  const [reportTarget, setReportTarget] = useState<{ type: 'post' | 'reply'; id: string } | null>(null);
  const [reportReason, setReportReason] = useState('');
  const [reportError, setReportError] = useState<string | null>(null);
  const [submittingReport, setSubmittingReport] = useState(false);

  // Delete Confirm Modal
  const [deleteTarget, setDeleteTarget] = useState<{ type: 'post' | 'reply'; id: string; postId?: string } | null>(null);
  const [deleting, setDeleting] = useState(false);

  // Admin Reports Modal
  const [reportsOpen, setReportsOpen] = useState(false);
  const [reports, setReports] = useState<ForumReport[]>([]);
  const [reportsLoading, setReportsLoading] = useState(false);
  const [reportsError, setReportsError] = useState<string | null>(null);

  const resolveAvatars = useCallback(async (userIds: string[]) => {
    const missing = Array.from(new Set(userIds.filter((id) => id && id !== userId)));
    if (missing.length === 0) return;
    const fetched = await fetchProfileAvatars(missing);
    if (Object.keys(fetched).length > 0) {
      setAvatarUrls((prev) => ({ ...prev, ...fetched }));
    }
  }, [userId]);

  const loadPosts = useCallback(
    async (categoryOverride?: string) => {
      if (!isAuthenticated) return;
      setPostsLoading(true);
      setPostsError(null);
      const res = await fetchForumPosts(userId, categoryOverride ?? selectedCategory);
      setPostsLoading(false);
      if (!res.ok) {
        setPostsError(res.error);
        return;
      }
      setPosts(res.data);
      resolveAvatars(res.data.map((p) => p.userId));
      setActivePost((prev) => {
        if (!prev) return null;
        return res.data.find((p) => p.id === prev.id) || prev;
      });
    },
    [isAuthenticated, userId, selectedCategory, resolveAvatars]
  );

  const loadReplies = useCallback(async (postId: string) => {
    setRepliesLoading(true);
    setRepliesError(null);
    const res = await fetchForumReplies(postId);
    setRepliesLoading(false);
    if (!res.ok) {
      setRepliesError(res.error);
      return;
    }
    setReplies(res.data);
    resolveAvatars(res.data.map((r) => r.userId));
  }, [resolveAvatars]);

  const loadReports = useCallback(async () => {
    setReportsLoading(true);
    setReportsError(null);
    const res = await fetchForumReports();
    setReportsLoading(false);
    if (!res.ok) {
      setReportsError(res.error);
      return;
    }
    setReports(res.data);
  }, []);

  useEffect(() => {
    if (!isAuthenticated || !userId) return;
    checkForumAdmin(userId).then((res) => {
      if (res.ok) setIsAdmin(res.data);
    });
    loadPosts();
  }, [isAuthenticated, userId, loadPosts]);

  // Dismiss context menu on click or Escape
  useEffect(() => {
    if (!contextMenu) return;
    const onClose = () => setContextMenu(null);
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setContextMenu(null);
    };
    window.addEventListener('click', onClose);
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('click', onClose);
      window.removeEventListener('keydown', onKey);
    };
  }, [contextMenu]);

  const openContextMenuAt = (xRaw: number, yRaw: number, target: Omit<ContextMenuState, 'x' | 'y'>) => {
    const isFeedMenu = target.scope === 'feed';
    const menuWidth = isFeedMenu ? 140 : 190;
    const menuHeight = isFeedMenu ? 54 : 210;
    const x = Math.min(xRaw, Math.max(8, window.innerWidth - menuWidth - 8));
    const y = Math.min(yRaw, Math.max(8, window.innerHeight - menuHeight - 8));
    setContextMenu({ x, y, ...target });
  };

  const openContextMenu = (e: React.MouseEvent, target: Omit<ContextMenuState, 'x' | 'y'>) => {
    e.preventDefault();
    e.stopPropagation();
    openContextMenuAt(e.clientX, e.clientY, target);
  };

  const startLongPress = (e: React.TouchEvent, target: Omit<ContextMenuState, 'x' | 'y'>) => {
    const touch = e.touches[0];
    if (!touch) return;
    if (longPressTimerRef.current) window.clearTimeout(longPressTimerRef.current);
    const tx = touch.clientX;
    const ty = touch.clientY;
    longPressTimerRef.current = window.setTimeout(() => {
      openContextMenuAt(tx, ty, target);
      longPressTimerRef.current = null;
    }, 450);
  };

  const cancelLongPress = () => {
    if (longPressTimerRef.current) {
      window.clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  const openTopic = (post: ForumPost) => {
    setActivePost(post);
    setActiveQuote(null);
    setMessageInput('');
    setReplyError(null);
    loadReplies(post.id);
  };

  const openCreateTopic = () => {
    setEditingPost(null);
    setTopicTitle('');
    setTopicBody('');
    setTopicCategory('General');
    setTopicError(null);
    setTopicModalOpen(true);
  };

  const openEditTopic = (post: ForumPost) => {
    setEditingPost(post);
    setTopicTitle(post.title);
    setTopicBody(post.body);
    setTopicCategory(post.category);
    setTopicError(null);
    setTopicModalOpen(true);
  };

  const handleSaveTopic = async (e: React.FormEvent) => {
    e.preventDefault();
    const t = topicTitle.trim();
    const b = topicBody.trim();
    if (t.length < FORUM_LIMITS.TITLE_MIN || t.length > FORUM_LIMITS.TITLE_MAX) {
      setTopicError(`Title must be ${FORUM_LIMITS.TITLE_MIN}–${FORUM_LIMITS.TITLE_MAX} characters.`);
      return;
    }
    if (b.length < FORUM_LIMITS.BODY_MIN || b.length > FORUM_LIMITS.BODY_MAX) {
      setTopicError(`Message must be ${FORUM_LIMITS.BODY_MIN}–${FORUM_LIMITS.BODY_MAX} characters.`);
      return;
    }
    if (topicCategory === 'Announcements' && !isAdmin) {
      setTopicError('Only admins can post in Announcements.');
      return;
    }
    setSavingTopic(true);
    setTopicError(null);
    const res = editingPost
      ? await updateForumPost({ postId: editingPost.id, title: t, body: b, category: topicCategory })
      : await createForumPost({ title: t, body: b, category: topicCategory, currentUserId: userId });
    setSavingTopic(false);
    if (!res.ok) {
      setTopicError(res.error);
      return;
    }
    setTopicModalOpen(false);
    showToast(editingPost ? 'Topic updated.' : 'Topic posted!', 'success');
    if (editingPost && activePost?.id === editingPost.id) {
      setActivePost((prev) =>
        prev ? { ...res.data, likesCount: prev.likesCount, repliesCount: prev.repliesCount, isLikedByMe: prev.isLikedByMe } : res.data
      );
    }
    loadPosts();
  };

  const handleTogglePin = async (post: ForumPost) => {
    if (!isAdmin) return;
    const res = await setForumPostPinned(post.id, !post.isPinned);
    if (!res.ok) {
      showToast(res.error, 'error');
      return;
    }
    showToast(res.data ? 'Topic pinned.' : 'Topic unpinned.', 'success');
    if (activePost?.id === post.id) {
      setActivePost((prev) => (prev ? { ...prev, isPinned: res.data } : null));
    }
    loadPosts();
  };

  const handleToggleLike = async (post: ForumPost) => {
    const res = await toggleForumLike({
      postId: post.id,
      currentlyLiked: post.isLikedByMe,
      currentUserId: userId,
    });
    if (!res.ok) {
      showToast(res.error, 'error');
      return;
    }
    const nowLiked = res.data;
    const delta = nowLiked && !post.isLikedByMe ? 1 : !nowLiked && post.isLikedByMe ? -1 : 0;
    setPosts((prev) =>
      prev.map((p) =>
        p.id === post.id ? { ...p, isLikedByMe: nowLiked, likesCount: Math.max(0, p.likesCount + delta) } : p
      )
    );
    setActivePost((prev) =>
      prev && prev.id === post.id
        ? { ...prev, isLikedByMe: nowLiked, likesCount: Math.max(0, prev.likesCount + delta) }
        : prev
    );
  };

  const quotePrefixLen = activeQuote ? buildQuotePrefix(activeQuote).length : 0;
  const maxMessageLen = Math.max(1, FORUM_LIMITS.REPLY_MAX - quotePrefixLen);
  const totalComposedLen = quotePrefixLen + messageInput.length;

  const feedQuotePrefixLen = feedReplyTarget ? buildQuotePrefix(feedReplyTarget.quote).length : 0;
  const maxFeedLen = Math.max(1, FORUM_LIMITS.BODY_MAX - feedQuotePrefixLen);
  const totalFeedLen = feedQuotePrefixLen + feedInput.length;

  const handleSendFeedMessage = async (e: React.FormEvent) => {
    e.preventDefault();
    const clean = feedInput.trim();
    if (!clean) {
      setFeedError(feedReplyTarget ? 'Write a reply before sending.' : 'Write a message before sending.');
      return;
    }

    if (feedReplyTarget) {
      const composed = composeReplyBody(feedReplyTarget.quote, clean);
      if (composed.length > FORUM_LIMITS.REPLY_MAX) {
        setFeedError(`Reply cannot exceed ${FORUM_LIMITS.REPLY_MAX} characters including the quote.`);
        return;
      }
      setFeedSending(true);
      setFeedError(null);
      const res = await createForumReply({
        postId: feedReplyTarget.postId,
        body: composed,
        currentUserId: userId,
      });
      setFeedSending(false);
      if (!res.ok) {
        setFeedError(res.error);
        return;
      }
      const targetPostId = feedReplyTarget.postId;
      setInlineReplies((prev) => ({
        ...prev,
        [targetPostId]: [...(prev[targetPostId] || []), res.data],
      }));
      setPosts((prev) =>
        prev.map((p) => (p.id === targetPostId ? { ...p, repliesCount: p.repliesCount + 1 } : p))
      );
      setFeedInput('');
      setFeedReplyTarget(null);
      showToast('Reply sent!', 'success');
      return;
    }

    if (clean.length < FORUM_LIMITS.BODY_MIN) {
      setFeedError(`Write at least ${FORUM_LIMITS.BODY_MIN} characters, or right-click/hold a chat to reply.`);
      return;
    }
    if (clean.length > FORUM_LIMITS.BODY_MAX) {
      setFeedError(`Message cannot exceed ${FORUM_LIMITS.BODY_MAX} characters.`);
      return;
    }
    const targetCategory =
      selectedCategory === 'All'
        ? 'General'
        : selectedCategory === 'Announcements' && !isAdmin
        ? 'General'
        : selectedCategory;
    const firstLine = clean.split('\n')[0]?.trim() || clean;
    const derivedTitle = (firstLine.length <= 60 ? firstLine : `${firstLine.slice(0, 57).trimEnd()}...`).slice(
      0,
      FORUM_LIMITS.TITLE_MAX
    );

    setFeedSending(true);
    setFeedError(null);
    const res = await createForumPost({
      title: derivedTitle,
      body: clean,
      category: targetCategory,
      currentUserId: userId,
    });
    setFeedSending(false);
    if (!res.ok) {
      setFeedError(res.error);
      return;
    }
    setFeedInput('');
    showToast('Message sent!', 'success');
    loadPosts();
  };

  const handleSendReply = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activePost) return;
    const clean = messageInput.trim();
    if (!clean) {
      setReplyError(activeQuote ? 'Write a reply before sending.' : 'Write a message before sending.');
      return;
    }
    const composed = composeReplyBody(activeQuote, clean);
    if (composed.length > FORUM_LIMITS.REPLY_MAX) {
      setReplyError(`Reply cannot exceed ${FORUM_LIMITS.REPLY_MAX} characters including the quote.`);
      return;
    }
    setSendingReply(true);
    setReplyError(null);
    const res = await createForumReply({ postId: activePost.id, body: composed, currentUserId: userId });
    setSendingReply(false);
    if (!res.ok) {
      setReplyError(res.error);
      return;
    }
    setReplies((prev) => [...prev, res.data]);
    setMessageInput('');
    setActiveQuote(null);
    setActivePost((prev) => (prev ? { ...prev, repliesCount: prev.repliesCount + 1 } : null));
    setPosts((prev) =>
      prev.map((p) => (p.id === activePost.id ? { ...p, repliesCount: p.repliesCount + 1 } : p))
    );
  };

  const handleSaveReplyEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingReply) return;
    const clean = editReplyBody.trim();
    if (!clean || clean.length > FORUM_LIMITS.REPLY_MAX) {
      setEditReplyError(`Reply must be 1–${FORUM_LIMITS.REPLY_MAX} characters.`);
      return;
    }
    setSavingReplyEdit(true);
    setEditReplyError(null);
    const res = await updateForumReply(editingReply.id, clean);
    setSavingReplyEdit(false);
    if (!res.ok) {
      setEditReplyError(res.error);
      return;
    }
    setReplies((prev) => prev.map((r) => (r.id === editingReply.id ? res.data : r)));
    setEditingReply(null);
    showToast('Reply updated.', 'success');
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    if (deleteTarget.type === 'post') {
      const res = await deleteForumPost(deleteTarget.id);
      setDeleting(false);
      if (!res.ok) {
        showToast(res.error, 'error');
        return;
      }
      setDeleteTarget(null);
      showToast('Topic deleted.', 'success');
      if (activePost?.id === deleteTarget.id) setActivePost(null);
      loadPosts();
    } else {
      const res = await deleteForumReply(deleteTarget.id);
      setDeleting(false);
      if (!res.ok) {
        showToast(res.error, 'error');
        return;
      }
      setDeleteTarget(null);
      showToast('Reply deleted.', 'success');
      setReplies((prev) => prev.filter((r) => r.id !== deleteTarget.id));
      if (deleteTarget.postId) {
        setActivePost((prev) =>
          prev && prev.id === deleteTarget.postId
            ? { ...prev, repliesCount: Math.max(0, prev.repliesCount - 1) }
            : prev
        );
      }
      loadPosts();
    }
  };

  const handleSubmitReport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reportTarget) return;
    const clean = reportReason.trim();
    if (clean.length < FORUM_LIMITS.REPORT_REASON_MIN || clean.length > FORUM_LIMITS.REPORT_REASON_MAX) {
      setReportError(`Reason must be ${FORUM_LIMITS.REPORT_REASON_MIN}–${FORUM_LIMITS.REPORT_REASON_MAX} characters.`);
      return;
    }
    setSubmittingReport(true);
    setReportError(null);
    const res = await submitForumReport({
      targetType: reportTarget.type,
      targetId: reportTarget.id,
      reason: clean,
      currentUserId: userId,
    });
    setSubmittingReport(false);
    if (!res.ok) {
      setReportError(res.error);
      return;
    }
    setReportTarget(null);
    setReportReason('');
    showToast('Report submitted for review.', 'success');
  };

  const handleReportAction = async (reportId: string, status: string) => {
    const res = await updateForumReportStatus(reportId, status);
    if (!res.ok) {
      showToast(res.error, 'error');
      return;
    }
    showToast(`Report marked as ${status}.`, 'success');
    loadReports();
  };

  const handleDeleteReportedTarget = async (report: ForumReport) => {
    const delRes =
      report.targetType.toLowerCase() === 'reply'
        ? await deleteForumReply(report.targetId)
        : await deleteForumPost(report.targetId);
    if (!delRes.ok) {
      showToast(delRes.error, 'error');
      return;
    }
    await updateForumReportStatus(report.id, 'resolved');
    showToast(`Reported ${report.targetType} deleted.`, 'success');
    loadReports();
    loadPosts();
  };

  const selectableCategories = isAdmin ? FORUM_CATEGORIES : FORUM_USER_CATEGORIES;

  return (
    <div className="mx-auto max-w-4xl space-y-5">
      {!activePost ? (
        <>
          {/* Header */}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h1 className="text-2xl font-extrabold text-slate-900 dark:text-white">
                Community Forum
              </h1>
              <p className="text-xs text-slate-500 dark:text-slate-300">
                {isAdmin
                  ? 'Admin moderation enabled • Manage announcements, pins, and reports'
                  : 'Discuss integrations, troubleshooting, and general topics with members'}
              </p>
            </div>
            <div className="flex items-center gap-2">
              {isAdmin && (
                <button
                  type="button"
                  onClick={() => {
                    setReportsOpen(true);
                    loadReports();
                  }}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-xs font-bold text-red-700 hover:bg-red-100 dark:border-red-900 dark:bg-red-950/50 dark:text-red-300"
                >
                  <Flag className="h-3.5 w-3.5" /> Reports
                </button>
              )}
              <button
                type="button"
                onClick={() => loadPosts()}
                className="rounded-xl border border-slate-200 bg-white p-2 text-slate-600 hover:bg-slate-50 dark:border-[#334E68] dark:bg-[#102A43] dark:text-slate-200"
                title="Refresh topics"
              >
                <RefreshCw className={`h-4 w-4 ${postsLoading ? 'animate-spin' : ''}`} />
              </button>
              <button
                type="button"
                onClick={openCreateTopic}
                className="inline-flex items-center gap-1.5 rounded-xl bg-[#00875A] px-3.5 py-2 text-xs font-bold text-white hover:bg-[#005A3C]"
              >
                <Plus className="h-4 w-4" /> Start a topic
              </button>
            </div>
          </div>

          {/* Categories */}
          <div className="flex flex-wrap gap-2">
            {(['All', ...FORUM_CATEGORIES] as const).map((cat) => (
              <button
                key={cat}
                type="button"
                onClick={() => {
                  setSelectedCategory(cat);
                  loadPosts(cat);
                }}
                className={`rounded-full px-3.5 py-1.5 text-xs font-bold transition ${
                  selectedCategory === cat
                    ? 'bg-[#00875A] text-white'
                    : 'bg-white text-slate-600 border border-slate-200 hover:bg-slate-50 dark:border-[#334E68] dark:bg-[#102A43] dark:text-slate-300'
                }`}
              >
                {cat}
              </button>
            ))}
          </div>

          {/* Posts list states */}
          {postsLoading ? (
            <div className="flex flex-col items-center justify-center rounded-2xl border border-slate-200 bg-white py-16 dark:border-[#334E68] dark:bg-[#102A43]">
              <RefreshCw className="h-6 w-6 animate-spin text-[#00875A]" />
              <p className="mt-3 text-xs font-semibold text-slate-500 dark:text-slate-300">
                Loading community topics...
              </p>
            </div>
          ) : postsError ? (
            <div className="flex flex-col items-center justify-center rounded-2xl border border-red-200 bg-red-50/70 p-10 text-center dark:border-red-900 dark:bg-red-950/30">
              <AlertCircle className="h-8 w-8 text-red-500" />
              <h3 className="mt-3 text-sm font-extrabold text-slate-900 dark:text-white">
                Could not load forum
              </h3>
              <p className="mt-1 max-w-md text-xs text-slate-600 dark:text-slate-300">{postsError}</p>
              <button
                type="button"
                onClick={() => loadPosts()}
                className="mt-4 rounded-xl border border-slate-300 bg-white px-4 py-2 text-xs font-bold text-slate-700 hover:bg-slate-50 dark:border-[#334E68] dark:bg-[#102A43] dark:text-white"
              >
                Retry
              </button>
            </div>
          ) : posts.length === 0 ? (
            <div className="flex flex-col items-center justify-center rounded-2xl border border-slate-200 bg-white p-14 text-center dark:border-[#334E68] dark:bg-[#102A43]">
              <MessageSquare className="h-10 w-10 text-slate-300 dark:text-slate-600" />
              <h3 className="mt-3 text-base font-extrabold text-slate-900 dark:text-white">
                {selectedCategory === 'All' ? 'No topics yet' : `No topics in ${selectedCategory}`}
              </h3>
              <p className="mt-1 text-xs text-slate-500 dark:text-slate-300">
                Be the first member to start a discussion.
              </p>
              <button
                type="button"
                onClick={openCreateTopic}
                className="mt-4 inline-flex items-center gap-1.5 rounded-xl bg-[#00875A] px-4 py-2 text-xs font-bold text-white hover:bg-[#005A3C]"
              >
                <Plus className="h-4 w-4" /> New Topic
              </button>
            </div>
          ) : (
            <div className="space-y-3">
              {posts.map((post) => {
                const isOwner = userId && post.userId === userId;
                const showTitle = !isQuickChatPost(post);
                const postInlineReplies = inlineReplies[post.id] || [];
                return (
                  <div
                    key={post.id}
                    onClick={() => openTopic(post)}
                    onContextMenu={(e) => openContextMenu(e, { type: 'post', scope: 'feed', post })}
                    onTouchStart={(e) => startLongPress(e, { type: 'post', scope: 'feed', post })}
                    onTouchEnd={cancelLongPress}
                    onTouchMove={cancelLongPress}
                    className="cursor-pointer rounded-2xl border border-slate-200 bg-white p-5 transition hover:border-[#00875A]/50 hover:shadow-sm dark:border-[#334E68]/80 dark:bg-[#102A43]"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <ForumMemberAvatar
                          userId={post.userId}
                          authorName={isOwner ? profile?.fullName || post.authorName : post.authorName}
                          avatarUrl={isOwner ? profile?.avatarUrl : post.authorAvatarUrl || avatarUrls[post.userId]}
                          isCurrentUser={Boolean(isOwner)}
                          sizeClass="h-8 w-8"
                          textClass="text-[11px]"
                        />
                        <div className="min-w-0">
                          <p className="truncate text-xs font-extrabold text-slate-900 dark:text-white">
                            {isOwner ? 'You' : post.authorName}
                          </p>
                          <p className="text-[10px] text-slate-400">{formatForumTime(post.createdAt)}</p>
                        </div>
                      </div>
                      <div className="flex items-center gap-2">
                        {post.isPinned && (
                          <span className="inline-flex items-center gap-1 rounded-md bg-[#E8F8F2] px-2 py-0.5 text-[10px] font-bold text-[#00875A] dark:bg-emerald-950 dark:text-emerald-300">
                            <Pin className="h-3 w-3" /> Pinned
                          </span>
                        )}
                        <CategoryBadge category={post.category} />
                      </div>
                    </div>
                    {showTitle && (
                      <h3 className="mt-2.5 text-sm font-extrabold text-slate-900 dark:text-white">
                        {post.title}
                      </h3>
                    )}
                    <p className="mt-1.5 whitespace-pre-line break-words text-sm leading-relaxed text-slate-700 dark:text-slate-200">
                      <ForumRichText text={post.body} />
                    </p>
                    <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2.5 text-xs dark:border-[#334E68]/60">
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          openTopic(post);
                        }}
                        className="inline-flex items-center gap-1 font-bold text-slate-500 hover:text-[#00875A] dark:text-slate-300"
                      >
                        <MessageSquare className="h-4 w-4" /> {post.repliesCount}{' '}
                        {post.repliesCount === 1 ? 'reply' : 'replies'}
                      </button>
                      <div className="flex items-center gap-3" onClick={(e) => e.stopPropagation()}>
                        <button
                          type="button"
                          onClick={() => handleToggleLike(post)}
                          className={`inline-flex items-center gap-1 font-bold ${
                            post.isLikedByMe ? 'text-red-500' : 'text-slate-500 hover:text-red-500 dark:text-slate-300'
                          }`}
                        >
                          <Heart className={`h-4 w-4 ${post.isLikedByMe ? 'fill-current' : ''}`} />
                          {post.likesCount}
                        </button>
                        {isAdmin && (
                          <button
                            type="button"
                            onClick={() => handleTogglePin(post)}
                            title={post.isPinned ? 'Unpin topic' : 'Pin topic'}
                            className={`rounded-lg p-1 ${
                              post.isPinned ? 'text-[#00875A]' : 'text-slate-400 hover:text-slate-700'
                            }`}
                          >
                            <Pin className="h-4 w-4" />
                          </button>
                        )}
                        {(isOwner || isAdmin) && (
                          <button
                            type="button"
                            onClick={() => setDeleteTarget({ type: 'post', id: post.id })}
                            title="Delete topic"
                            className="rounded-lg p-1 text-red-500 hover:bg-red-50 dark:hover:bg-red-950/40"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        )}
                      </div>
                    </div>

                    {postInlineReplies.length > 0 && (
                      <div className="mt-3 space-y-2.5" onClick={(e) => e.stopPropagation()}>
                        {postInlineReplies.map((reply) => {
                          const parsed = parseQuotedMessage(reply.body);
                          const isOwnReply = Boolean(userId && reply.userId === userId);
                          const rAvatar = isOwnReply
                            ? profile?.avatarUrl
                            : reply.authorAvatarUrl || avatarUrls[reply.userId];
                          const rName = isOwnReply ? profile?.fullName || reply.authorName : reply.authorName;
                          return (
                            <div
                              key={reply.id}
                              className={`flex items-end gap-2 ${isOwnReply ? 'justify-end' : 'justify-start'}`}
                            >
                              {!isOwnReply && (
                                <ForumMemberAvatar
                                  userId={reply.userId}
                                  authorName={rName}
                                  avatarUrl={rAvatar}
                                  isCurrentUser={false}
                                  sizeClass="h-7 w-7"
                                  textClass="text-[10px]"
                                />
                              )}
                              <div
                                onContextMenu={(e) =>
                                  openContextMenu(e, { type: 'reply', scope: 'feed', post, reply })
                                }
                                onTouchStart={(e) =>
                                  startLongPress(e, { type: 'reply', scope: 'feed', post, reply })
                                }
                                onTouchEnd={cancelLongPress}
                                onTouchMove={cancelLongPress}
                                className={`max-w-[82%] border px-3 py-2 text-xs shadow-sm ${
                                  isOwnReply
                                    ? 'rounded-2xl rounded-br-sm border-[#00875A]/25 bg-[#00875A]/15 text-slate-900 dark:border-[#00B074]/30 dark:bg-[#00875A]/25 dark:text-white'
                                    : 'rounded-2xl rounded-bl-sm border-slate-200 bg-slate-50 text-slate-800 dark:border-[#334E68]/80 dark:bg-[#0A192F] dark:text-slate-100'
                                }`}
                              >
                                <div className="flex items-center justify-between gap-2">
                                  <span
                                    className={`text-[10px] font-extrabold ${
                                      isOwnReply ? 'text-[#006B47] dark:text-[#34D399]' : 'text-slate-900 dark:text-white'
                                    }`}
                                  >
                                    {isOwnReply ? 'You' : reply.authorName}
                                  </span>
                                  <span className="text-[9px] text-slate-400">
                                    {formatForumTime(reply.createdAt)}
                                  </span>
                                </div>
                                {parsed.quoteText && (
                                  <div className="mt-1 rounded-md border-l-4 border-[#00875A] bg-black/5 px-2 py-1 text-[11px] text-slate-600 dark:bg-white/5 dark:text-slate-300">
                                    {parsed.quoteAuthor && (
                                      <p className="text-[10px] font-bold text-[#00875A] dark:text-[#00B074]">
                                        {parsed.quoteAuthor}
                                      </p>
                                    )}
                                    <p className="line-clamp-1">
                                      <ForumRichText text={parsed.quoteText} />
                                    </p>
                                  </div>
                                )}
                                <p className="mt-1 whitespace-pre-line break-words text-xs leading-relaxed">
                                  <ForumRichText text={parsed.messageBody} />
                                </p>
                              </div>
                              {isOwnReply && (
                                <ForumMemberAvatar
                                  userId={reply.userId}
                                  authorName={rName}
                                  avatarUrl={rAvatar}
                                  isCurrentUser={true}
                                  sizeClass="h-7 w-7"
                                  textClass="text-[10px]"
                                />
                              )}
                            </div>
                          );
                        })}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}

          {/* Persistent feed bottom composer: "Write a message..." initially, switches to "Write a reply..." */}
          <form
            onSubmit={handleSendFeedMessage}
            className="sticky bottom-2 z-20 rounded-2xl border border-slate-200 bg-white/95 p-3 shadow-lg backdrop-blur dark:border-[#334E68] dark:bg-[#102A43]/95"
          >
            {feedReplyTarget && (
              <div className="mb-2 flex items-center justify-between gap-2 rounded-xl border-l-4 border-[#00875A] bg-[#00875A]/10 px-3 py-1.5">
                <div className="min-w-0 flex-1">
                  <p className="text-[11px] font-bold text-[#00875A] dark:text-[#00B074]">
                    Replying to {feedReplyTarget.quote.authorName}
                  </p>
                  <p className="truncate text-xs text-slate-600 dark:text-slate-300">
                    {feedReplyTarget.quote.snippet}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setFeedReplyTarget(null);
                    setFeedError(null);
                  }}
                  className="rounded-lg p-1 text-slate-500 hover:bg-black/10"
                  title="Cancel reply"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            )}
            <div className="flex items-center gap-2.5">
              <ForumMemberAvatar
                userId={userId}
                authorName={profile?.fullName || 'You'}
                avatarUrl={profile?.avatarUrl}
                isCurrentUser={true}
                sizeClass="h-9 w-9"
                textClass="text-xs"
              />
              <textarea
                ref={feedInputRef}
                rows={1}
                value={feedInput}
                onChange={(e) => {
                  if (e.target.value.length <= maxFeedLen) {
                    setFeedInput(e.target.value);
                    setFeedError(null);
                  }
                }}
                placeholder={feedReplyTarget ? 'Write a reply...' : 'Write a message...'}
                className="min-h-[42px] flex-1 resize-none rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
              <button
                type="submit"
                disabled={feedSending || !feedInput.trim()}
                className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[#00875A] text-white hover:bg-[#005A3C] disabled:opacity-50"
                title={feedReplyTarget ? 'Send reply' : 'Send message'}
              >
                <Send className="h-4 w-4" />
              </button>
            </div>
            <div className="mt-1.5 flex items-center justify-between gap-2 px-1">
              <span className={`text-[11px] ${feedError ? 'font-semibold text-red-500' : 'text-slate-400'}`}>
                {feedError || (feedReplyTarget ? 'Quote saved inside reply' : 'Right-click or hold a chat to reply')}
              </span>
              <span
                className={`text-[11px] font-semibold ${
                  totalFeedLen >= FORUM_LIMITS.BODY_MAX ? 'text-red-500' : 'text-slate-500 dark:text-slate-300'
                }`}
              >
                {totalFeedLen}/{FORUM_LIMITS.BODY_MAX}
              </span>
            </div>
          </form>
        </>
      ) : (
        /* TOPIC DETAIL VIEW */
        <div className="space-y-4">
          <div className="flex items-center justify-between gap-2">
            <button
              type="button"
              onClick={() => {
                setActivePost(null);
                setActiveQuote(null);
              }}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-50 dark:border-[#334E68] dark:bg-[#102A43] dark:text-slate-200"
            >
              <ArrowLeft className="h-4 w-4" /> Back to Topics
            </button>
            <span className="text-[11px] font-semibold text-slate-400">
              Right-click any message to reply with a quote
            </span>
          </div>

          {/* Opening Post */}
          <div
            onContextMenu={(e) => openContextMenu(e, { type: 'post', post: activePost })}
            className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-[#334E68] dark:bg-[#102A43]"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                {activePost.isPinned && (
                  <span className="inline-flex items-center gap-1 rounded-md bg-[#E8F8F2] px-2 py-0.5 text-[10px] font-bold text-[#00875A] dark:bg-emerald-950 dark:text-emerald-300">
                    <Pin className="h-3 w-3" /> Pinned
                  </span>
                )}
                <CategoryBadge category={activePost.category} />
              </div>
              <span className="text-[11px] text-slate-400">{formatForumTime(activePost.createdAt)}</span>
            </div>
            <h2 className="mt-3 text-lg font-extrabold text-slate-900 dark:text-white">
              {activePost.title}
            </h2>
            <div className="mt-2.5 flex items-center gap-2.5">
              <ForumMemberAvatar
                userId={activePost.userId}
                authorName={
                  userId && activePost.userId === userId
                    ? profile?.fullName || activePost.authorName
                    : activePost.authorName
                }
                avatarUrl={
                  userId && activePost.userId === userId
                    ? profile?.avatarUrl
                    : activePost.authorAvatarUrl || avatarUrls[activePost.userId]
                }
                isCurrentUser={Boolean(userId && activePost.userId === userId)}
                sizeClass="h-9 w-9"
                textClass="text-xs"
              />
              <div className="min-w-0">
                <p className="truncate text-xs font-extrabold text-slate-900 dark:text-white">
                  {userId && activePost.userId === userId
                    ? `${activePost.authorName} (You)`
                    : activePost.authorName}
                </p>
                <p className="text-[11px] text-slate-400">{formatForumTime(activePost.createdAt)}</p>
              </div>
            </div>
            <p className="mt-3.5 whitespace-pre-line text-sm leading-relaxed text-slate-700 dark:text-slate-200">
              <ForumRichText text={activePost.body} />
            </p>
            <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3 text-xs dark:border-[#334E68]/60">
              <div className="flex items-center gap-4">
                <button
                  type="button"
                  onClick={() => handleToggleLike(activePost)}
                  className={`inline-flex items-center gap-1 font-bold ${
                    activePost.isLikedByMe ? 'text-red-500' : 'text-slate-500 hover:text-red-500 dark:text-slate-300'
                  }`}
                >
                  <Heart className={`h-4 w-4 ${activePost.isLikedByMe ? 'fill-current' : ''}`} />
                  {activePost.likesCount}
                </button>
                <span className="inline-flex items-center gap-1 font-bold text-slate-500 dark:text-slate-300">
                  <MessageSquare className="h-4 w-4" /> {activePost.repliesCount} replies
                </span>
              </div>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setActiveQuote(buildQuoteTarget(activePost.authorName, activePost.body))}
                  className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1.5 font-bold text-[#00875A] hover:bg-[#E8F8F2] dark:text-[#00B074] dark:hover:bg-emerald-950/40"
                >
                  <CornerUpLeft className="h-3.5 w-3.5" /> Reply
                </button>
                {userId === activePost.userId && (
                  <button
                    type="button"
                    onClick={() => openEditTopic(activePost)}
                    className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-[#1B3A5A]"
                    title="Edit topic"
                  >
                    <Pencil className="h-4 w-4" />
                  </button>
                )}
                {(userId === activePost.userId || isAdmin) && (
                  <button
                    type="button"
                    onClick={() => setDeleteTarget({ type: 'post', id: activePost.id })}
                    className="rounded-lg p-1.5 text-red-500 hover:bg-red-50 dark:hover:bg-red-950/40"
                    title="Delete topic"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
                {userId !== activePost.userId && (
                  <button
                    type="button"
                    onClick={() => {
                      setReportTarget({ type: 'post', id: activePost.id });
                      setReportReason('');
                      setReportError(null);
                    }}
                    className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-[#1B3A5A]"
                    title="Report topic"
                  >
                    <Flag className="h-4 w-4" />
                  </button>
                )}
              </div>
            </div>
          </div>

          {/* Replies */}
          <div className="space-y-2.5">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-extrabold uppercase tracking-wider text-slate-500 dark:text-slate-300">
                Replies
              </h3>
              <button
                type="button"
                onClick={() => loadReplies(activePost.id)}
                className="text-xs font-bold text-[#00875A] hover:underline"
              >
                Refresh
              </button>
            </div>

            {repliesLoading ? (
              <div className="flex justify-center rounded-2xl border border-slate-200 bg-white py-10 dark:border-[#334E68] dark:bg-[#102A43]">
                <RefreshCw className="h-5 w-5 animate-spin text-[#00875A]" />
              </div>
            ) : repliesError ? (
              <div className="rounded-2xl border border-red-200 bg-red-50/70 p-6 text-center text-xs text-red-700 dark:border-red-900 dark:bg-red-950/30 dark:text-red-300">
                <p>{repliesError}</p>
                <button
                  type="button"
                  onClick={() => loadReplies(activePost.id)}
                  className="mt-2 font-bold underline"
                >
                  Retry
                </button>
              </div>
            ) : replies.length === 0 ? (
              <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center dark:border-[#334E68] dark:bg-[#102A43]">
                <p className="text-sm font-bold text-slate-700 dark:text-slate-200">No replies yet</p>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  Start the conversation below.
                </p>
              </div>
            ) : (
              <div className="space-y-3 rounded-2xl border border-slate-200/80 bg-slate-50/70 p-3 sm:p-4 dark:border-[#334E68]/60 dark:bg-[#0A192F]/60">
                {replies.map((reply) => {
                  const parsed = parseQuotedMessage(reply.body);
                  const isOwn = Boolean(userId && reply.userId === userId);
                  const avatarUrl = isOwn
                    ? profile?.avatarUrl
                    : reply.authorAvatarUrl || avatarUrls[reply.userId];
                  const displayName = isOwn ? profile?.fullName || reply.authorName : reply.authorName;

                  return (
                    <div
                      key={reply.id}
                      className={`flex items-end gap-2 ${isOwn ? 'justify-end' : 'justify-start'}`}
                    >
                      {!isOwn && (
                        <ForumMemberAvatar
                          userId={reply.userId}
                          authorName={displayName}
                          avatarUrl={avatarUrl}
                          isCurrentUser={false}
                          sizeClass="h-8 w-8"
                          textClass="text-[11px]"
                        />
                      )}

                      <div
                        onContextMenu={(e) => openContextMenu(e, { type: 'reply', reply })}
                        className={`max-w-[82%] min-w-[140px] border px-3.5 py-2.5 shadow-sm transition sm:max-w-[74%] ${
                          isOwn
                            ? 'rounded-2xl rounded-br-sm border-[#00875A]/25 bg-[#00875A]/15 text-slate-900 dark:border-[#00B074]/30 dark:bg-[#00875A]/25 dark:text-white'
                            : 'rounded-2xl rounded-bl-sm border-slate-200 bg-white text-slate-800 dark:border-[#334E68]/80 dark:bg-[#102A43] dark:text-slate-100'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-3">
                          <span
                            className={`text-[11px] font-extrabold ${
                              isOwn ? 'text-[#006B47] dark:text-[#34D399]' : 'text-slate-900 dark:text-white'
                            }`}
                          >
                            {isOwn ? 'You' : reply.authorName}
                          </span>
                          <span className="shrink-0 text-[10px] text-slate-400">
                            {formatForumTime(reply.createdAt)}
                          </span>
                        </div>
                        {parsed.quoteText && (
                          <div className="mt-1.5 rounded-lg border-l-4 border-[#00875A] bg-black/5 px-2.5 py-1.5 text-xs text-slate-600 dark:bg-white/5 dark:text-slate-300">
                            {parsed.quoteAuthor && (
                              <p className="text-[11px] font-bold text-[#00875A] dark:text-[#00B074]">
                                {parsed.quoteAuthor}
                              </p>
                            )}
                            <p className="line-clamp-2">
                              <ForumRichText text={parsed.quoteText} />
                            </p>
                          </div>
                        )}
                        <p className="mt-1.5 whitespace-pre-line break-words text-sm leading-relaxed">
                          <ForumRichText text={parsed.messageBody} />
                        </p>
                      </div>

                      {isOwn && (
                        <ForumMemberAvatar
                          userId={reply.userId}
                          authorName={displayName}
                          avatarUrl={avatarUrl}
                          isCurrentUser={true}
                          sizeClass="h-8 w-8"
                          textClass="text-[11px]"
                        />
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Reply Composer */}
          <form
            onSubmit={handleSendReply}
            className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm dark:border-[#334E68] dark:bg-[#102A43]"
          >
            {activeQuote && (
              <div className="mb-3 flex items-center justify-between gap-2 rounded-xl border-l-4 border-[#00875A] bg-[#00875A]/10 px-3 py-2">
                <div className="min-w-0 flex-1">
                  <p className="text-[11px] font-bold text-[#00875A] dark:text-[#00B074]">
                    Replying to {activeQuote.authorName}
                  </p>
                  <p className="truncate text-xs text-slate-600 dark:text-slate-300">
                    {activeQuote.snippet}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setActiveQuote(null)}
                  className="rounded-lg p-1 text-slate-500 hover:bg-black/10"
                  title="Cancel quote"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            )}
            <div className="flex items-center gap-2.5">
              <ForumMemberAvatar
                userId={userId}
                authorName={profile?.fullName || 'You'}
                avatarUrl={profile?.avatarUrl}
                isCurrentUser={true}
                sizeClass="h-9 w-9"
                textClass="text-xs"
              />
              <textarea
                ref={detailInputRef}
                rows={2}
                value={messageInput}
                onChange={(e) => {
                  if (e.target.value.length <= maxMessageLen) {
                    setMessageInput(e.target.value);
                    setReplyError(null);
                  }
                }}
                placeholder={activeQuote ? 'Write a reply...' : 'Write a message...'}
                className="flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
            </div>
            <div className="mt-2 flex items-center justify-between gap-2">
              <span className={`text-[11px] ${replyError ? 'font-semibold text-red-500' : 'text-slate-400'}`}>
                {replyError || (activeQuote ? 'Quote saved inside reply' : '')}
              </span>
              <div className="flex items-center gap-3">
                <span
                  className={`text-[11px] font-semibold ${
                    totalComposedLen >= FORUM_LIMITS.REPLY_MAX ? 'text-red-500' : 'text-slate-500 dark:text-slate-300'
                  }`}
                >
                  {totalComposedLen}/{FORUM_LIMITS.REPLY_MAX}
                </span>
                <button
                  type="submit"
                  disabled={sendingReply || !messageInput.trim()}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#00875A] px-4 py-2 text-xs font-bold text-white hover:bg-[#005A3C] disabled:opacity-50"
                >
                  <Send className="h-3.5 w-3.5" /> {sendingReply ? 'Sending...' : 'Send'}
                </button>
              </div>
            </div>
          </form>
        </div>
      )}

      {/* Right-click / long-press popup box */}
      {contextMenu && (
        <div
          style={{ left: contextMenu.x, top: contextMenu.y }}
          onClick={(e) => e.stopPropagation()}
          className={`fixed z-50 overflow-hidden rounded-xl border border-slate-200 bg-white py-1 text-xs font-semibold shadow-xl dark:border-[#334E68] dark:bg-[#102A43] ${
            contextMenu.scope === 'feed' ? 'w-32' : 'w-44'
          }`}
        >
          {contextMenu.scope === 'feed' ? (
            <button
              type="button"
              onClick={() => {
                if (contextMenu.type === 'post' && contextMenu.post) {
                  setFeedReplyTarget({
                    postId: contextMenu.post.id,
                    quote: buildQuoteTarget(contextMenu.post.authorName, contextMenu.post.body),
                  });
                } else if (contextMenu.type === 'reply' && contextMenu.reply && contextMenu.post) {
                  setFeedReplyTarget({
                    postId: contextMenu.post.id,
                    quote: buildQuoteTarget(contextMenu.reply.authorName, contextMenu.reply.body),
                  });
                }
                setContextMenu(null);
                window.setTimeout(() => feedInputRef.current?.focus(), 0);
              }}
              className="flex w-full items-center gap-2 px-3.5 py-2 text-left font-bold text-[#00875A] hover:bg-slate-50 dark:text-[#00B074] dark:hover:bg-[#1B3A5A]"
            >
              <CornerUpLeft className="h-3.5 w-3.5" /> Reply
            </button>
          ) : contextMenu.type === 'post' && contextMenu.post ? (
            <>
              <button
                type="button"
                onClick={() => {
                  const p = contextMenu.post!;
                  if (!activePost || activePost.id !== p.id) openTopic(p);
                  setActiveQuote(buildQuoteTarget(p.authorName, p.body));
                  setContextMenu(null);
                  window.setTimeout(() => detailInputRef.current?.focus(), 0);
                }}
                className="flex w-full items-center gap-2 px-3.5 py-2 text-left font-bold text-[#00875A] hover:bg-slate-50 dark:text-[#00B074] dark:hover:bg-[#1B3A5A]"
              >
                <CornerUpLeft className="h-3.5 w-3.5" /> Reply
              </button>
              {isAdmin && (
                <button
                  type="button"
                  onClick={() => {
                    handleTogglePin(contextMenu.post!);
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-slate-700 hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-[#1B3A5A]"
                >
                  <Pin className="h-3.5 w-3.5" /> {contextMenu.post.isPinned ? 'Unpin topic' : 'Pin topic'}
                </button>
              )}
              {userId === contextMenu.post.userId && (
                <button
                  type="button"
                  onClick={() => {
                    openEditTopic(contextMenu.post!);
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-slate-700 hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-[#1B3A5A]"
                >
                  <Pencil className="h-3.5 w-3.5" /> Edit topic
                </button>
              )}
              {(userId === contextMenu.post.userId || isAdmin) && (
                <button
                  type="button"
                  onClick={() => {
                    setDeleteTarget({ type: 'post', id: contextMenu.post!.id });
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-red-600 hover:bg-red-50 dark:hover:bg-red-950/40"
                >
                  <Trash2 className="h-3.5 w-3.5" /> Delete topic
                </button>
              )}
              {userId !== contextMenu.post.userId && (
                <button
                  type="button"
                  onClick={() => {
                    setReportTarget({ type: 'post', id: contextMenu.post!.id });
                    setReportReason('');
                    setReportError(null);
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-red-600 hover:bg-red-50 dark:hover:bg-red-950/40"
                >
                  <Flag className="h-3.5 w-3.5" /> Report topic
                </button>
              )}
            </>
          ) : contextMenu.type === 'reply' && contextMenu.reply ? (
            <>
              <button
                type="button"
                onClick={() => {
                  const r = contextMenu.reply!;
                  setActiveQuote(buildQuoteTarget(r.authorName, r.body));
                  setContextMenu(null);
                  window.setTimeout(() => detailInputRef.current?.focus(), 0);
                }}
                className="flex w-full items-center gap-2 px-3.5 py-2 text-left font-bold text-[#00875A] hover:bg-slate-50 dark:text-[#00B074] dark:hover:bg-[#1B3A5A]"
              >
                <CornerUpLeft className="h-3.5 w-3.5" /> Reply
              </button>
              {userId === contextMenu.reply.userId && (
                <button
                  type="button"
                  onClick={() => {
                    setEditingReply(contextMenu.reply!);
                    setEditReplyBody(contextMenu.reply!.body);
                    setEditReplyError(null);
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-slate-700 hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-[#1B3A5A]"
                >
                  <Pencil className="h-3.5 w-3.5" /> Edit reply
                </button>
              )}
              {(userId === contextMenu.reply.userId || isAdmin) && (
                <button
                  type="button"
                  onClick={() => {
                    setDeleteTarget({
                      type: 'reply',
                      id: contextMenu.reply!.id,
                      postId: contextMenu.reply!.postId,
                    });
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-red-600 hover:bg-red-50 dark:hover:bg-red-950/40"
                >
                  <Trash2 className="h-3.5 w-3.5" /> Delete reply
                </button>
              )}
              {userId !== contextMenu.reply.userId && (
                <button
                  type="button"
                  onClick={() => {
                    setReportTarget({ type: 'reply', id: contextMenu.reply!.id });
                    setReportReason('');
                    setReportError(null);
                    setContextMenu(null);
                  }}
                  className="flex w-full items-center gap-2 px-3.5 py-2 text-left text-red-600 hover:bg-red-50 dark:hover:bg-red-950/40"
                >
                  <Flag className="h-3.5 w-3.5" /> Report reply
                </button>
              )}
            </>
          ) : null}
        </div>
      )}

      {/* Create / Edit Topic Modal */}
      {topicModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleSaveTopic}
            className="w-full max-w-lg space-y-4 rounded-3xl border border-slate-200 bg-white p-6 dark:border-[#334E68] dark:bg-[#102A43]"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
                {editingPost ? 'Edit Topic' : 'New Community Topic'}
              </h3>
              <button type="button" onClick={() => setTopicModalOpen(false)} className="rounded-lg p-1 text-slate-400">
                <X className="h-4 w-4" />
              </button>
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-slate-600 dark:text-slate-300">Category</label>
              <select
                value={topicCategory}
                onChange={(e) => setTopicCategory(e.target.value)}
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2.5 text-xs font-bold outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              >
                {selectableCategories.map((cat) => (
                  <option key={cat} value={cat}>
                    {cat}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-slate-600 dark:text-slate-300">Title</label>
              <input
                type="text"
                value={topicTitle}
                onChange={(e) => {
                  if (e.target.value.length <= FORUM_LIMITS.TITLE_MAX) {
                    setTopicTitle(e.target.value);
                    setTopicError(null);
                  }
                }}
                placeholder="Brief summary of your topic"
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm font-semibold outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
              <div className="mt-1 flex justify-between text-[11px] text-slate-400">
                <span>3–120 characters</span>
                <span>{topicTitle.length}/{FORUM_LIMITS.TITLE_MAX}</span>
              </div>
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-slate-600 dark:text-slate-300">Message</label>
              <textarea
                rows={5}
                value={topicBody}
                onChange={(e) => {
                  if (e.target.value.length <= FORUM_LIMITS.BODY_MAX) {
                    setTopicBody(e.target.value);
                    setTopicError(null);
                  }
                }}
                placeholder="Share details, questions, or ideas..."
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
              <div className="mt-1 flex justify-between text-[11px] text-slate-400">
                <span>5–3000 characters</span>
                <span>{topicBody.length}/{FORUM_LIMITS.BODY_MAX}</span>
              </div>
            </div>
            {topicError && <p className="text-xs font-semibold text-red-500">{topicError}</p>}
            <div className="flex gap-3">
              <button
                type="button"
                onClick={() => setTopicModalOpen(false)}
                className="flex-1 rounded-xl border border-slate-200 py-2.5 text-xs font-bold text-slate-600 dark:border-[#334E68] dark:text-slate-300"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={savingTopic}
                className="flex-1 rounded-xl bg-[#00875A] py-2.5 text-xs font-bold text-white hover:bg-[#005A3C] disabled:opacity-50"
              >
                {savingTopic ? 'Saving...' : editingPost ? 'Save Changes' : 'Post Topic'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Edit Reply Modal */}
      {editingReply && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleSaveReplyEdit}
            className="w-full max-w-md space-y-4 rounded-3xl border border-slate-200 bg-white p-6 dark:border-[#334E68] dark:bg-[#102A43]"
          >
            <h3 className="text-base font-extrabold text-slate-900 dark:text-white">Edit Reply</h3>
            <div>
              <textarea
                rows={4}
                value={editReplyBody}
                onChange={(e) => {
                  if (e.target.value.length <= FORUM_LIMITS.REPLY_MAX) {
                    setEditReplyBody(e.target.value);
                    setEditReplyError(null);
                  }
                }}
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm outline-none focus:border-[#00875A] dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
              <p className="mt-1 text-right text-[11px] text-slate-400">
                {editReplyBody.length}/{FORUM_LIMITS.REPLY_MAX}
              </p>
            </div>
            {editReplyError && <p className="text-xs font-semibold text-red-500">{editReplyError}</p>}
            <div className="flex gap-3">
              <button
                type="button"
                onClick={() => setEditingReply(null)}
                className="flex-1 rounded-xl border border-slate-200 py-2.5 text-xs font-bold text-slate-600 dark:border-[#334E68] dark:text-slate-300"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={savingReplyEdit}
                className="flex-1 rounded-xl bg-[#00875A] py-2.5 text-xs font-bold text-white disabled:opacity-50"
              >
                {savingReplyEdit ? 'Saving...' : 'Save'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Report Modal */}
      {reportTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleSubmitReport}
            className="w-full max-w-md space-y-4 rounded-3xl border border-slate-200 bg-white p-6 dark:border-[#334E68] dark:bg-[#102A43]"
          >
            <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
              Report {reportTarget.type}
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-300">
              Tell moderators why this {reportTarget.type} should be reviewed.
            </p>
            <div>
              <textarea
                rows={4}
                value={reportReason}
                onChange={(e) => {
                  if (e.target.value.length <= FORUM_LIMITS.REPORT_REASON_MAX) {
                    setReportReason(e.target.value);
                    setReportError(null);
                  }
                }}
                placeholder="Describe the issue..."
                className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm outline-none focus:border-red-500 dark:border-[#334E68] dark:bg-[#0A192F] dark:text-white"
              />
              <div className="mt-1 flex justify-between text-[11px] text-slate-400">
                <span>5–500 characters</span>
                <span>{reportReason.length}/{FORUM_LIMITS.REPORT_REASON_MAX}</span>
              </div>
            </div>
            {reportError && <p className="text-xs font-semibold text-red-500">{reportError}</p>}
            <div className="flex gap-3">
              <button
                type="button"
                onClick={() => setReportTarget(null)}
                className="flex-1 rounded-xl border border-slate-200 py-2.5 text-xs font-bold text-slate-600 dark:border-[#334E68] dark:text-slate-300"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submittingReport}
                className="flex-1 rounded-xl bg-red-600 py-2.5 text-xs font-bold text-white hover:bg-red-700 disabled:opacity-50"
              >
                {submittingReport ? 'Submitting...' : 'Submit Report'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Delete Confirm Modal */}
      {deleteTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
          <div className="w-full max-w-sm space-y-4 rounded-3xl border border-slate-200 bg-white p-6 dark:border-[#334E68] dark:bg-[#102A43]">
            <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
              Delete {deleteTarget.type}?
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-300">This action cannot be undone.</p>
            <div className="flex gap-3">
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                className="flex-1 rounded-xl border border-slate-200 py-2.5 text-xs font-bold text-slate-600 dark:border-[#334E68] dark:text-slate-300"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deleting}
                onClick={handleConfirmDelete}
                className="flex-1 rounded-xl bg-red-600 py-2.5 text-xs font-bold text-white hover:bg-red-700 disabled:opacity-50"
              >
                {deleting ? 'Deleting...' : 'Delete'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Admin Reports Modal */}
      {reportsOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
          <div className="flex max-h-[85vh] w-full max-w-lg flex-col rounded-3xl border border-slate-200 bg-white p-6 dark:border-[#334E68] dark:bg-[#102A43]">
            <div className="flex items-center justify-between">
              <h3 className="inline-flex items-center gap-2 text-base font-extrabold text-slate-900 dark:text-white">
                <Flag className="h-4 w-4 text-red-500" /> Moderation Reports
              </h3>
              <button type="button" onClick={() => setReportsOpen(false)} className="rounded-lg p-1 text-slate-400">
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="mt-4 flex-1 space-y-3 overflow-y-auto">
              {reportsLoading ? (
                <div className="flex justify-center py-10">
                  <RefreshCw className="h-5 w-5 animate-spin text-[#00875A]" />
                </div>
              ) : reportsError ? (
                <div className="text-center text-xs text-red-500">
                  <p>{reportsError}</p>
                  <button type="button" onClick={loadReports} className="mt-2 font-bold underline">
                    Retry
                  </button>
                </div>
              ) : reports.length === 0 ? (
                <div className="flex flex-col items-center py-10 text-center">
                  <CheckCircle2 className="h-8 w-8 text-[#00875A]" />
                  <p className="mt-2 text-sm font-bold text-slate-800 dark:text-white">No reports to review</p>
                  <p className="text-xs text-slate-500 dark:text-slate-300">Everything looks clear.</p>
                </div>
              ) : (
                reports.map((report) => (
                  <div
                    key={report.id}
                    className="rounded-2xl border border-slate-200 bg-slate-50 p-3.5 text-xs dark:border-[#334E68] dark:bg-[#0A192F]/70"
                  >
                    <div className="flex items-center justify-between">
                      <span className="font-bold uppercase text-amber-600 dark:text-amber-400">
                        {report.targetType} • {report.status}
                      </span>
                      <span className="text-[10px] text-slate-400">{formatForumTime(report.createdAt)}</span>
                    </div>
                    <p className="mt-1.5 text-slate-700 dark:text-slate-200">{report.reason}</p>
                    <div className="mt-3 flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() => handleReportAction(report.id, 'dismissed')}
                        className="rounded-lg border border-slate-300 px-3 py-1.5 font-bold text-slate-700 hover:bg-slate-100 dark:border-[#334E68] dark:text-slate-200"
                      >
                        Dismiss
                      </button>
                      <button
                        type="button"
                        onClick={() => handleReportAction(report.id, 'resolved')}
                        className="rounded-lg bg-[#00875A] px-3 py-1.5 font-bold text-white hover:bg-[#005A3C]"
                      >
                        Resolve
                      </button>
                      <button
                        type="button"
                        onClick={() => handleDeleteReportedTarget(report)}
                        className="rounded-lg bg-red-600 px-3 py-1.5 font-bold text-white hover:bg-red-700"
                      >
                        Delete {report.targetType}
                      </button>
                    </div>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
