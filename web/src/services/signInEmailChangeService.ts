import { gatewayRequest, sanitizeFriendlyError } from '../lib/supabaseGateway';

/**
 * Isolated in-memory helper for the Sign In "Change email?" flow.
 *
 * Strictly separate from the app's login state:
 * - Never reads or writes localStorage / StoredSession.
 * - Never dispatches SESSION_EXPIRED_EVENT.
 * - Never calls the app's Sign In function or sends a sign-in OTP.
 * - Never updates `public.users.email`.
 */
export interface TempEmailChangeSession {
  accessToken: string;
  refreshToken: string;
  currentEmail: string;
  newEmail: string;
}

interface AuthResponseBody {
  access_token?: string;
  refresh_token?: string;
  user?: {
    id?: string;
    email?: string;
  };
  email?: string;
  msg?: string;
  message?: string;
  error?: string | { message?: string };
  error_description?: string;
}

export interface DualVerifyOutcome {
  currentVerified: boolean;
  newVerified: boolean;
  updatedSession: TempEmailChangeSession;
  confirmedAuthEmail: string | null;
  errorMessage: string | null;
}

type ErrorContext = 'password_signin' | 'request_email_change' | 'verify_otp';

function extractRawError(
  data: AuthResponseBody | null,
  rawText: string
): string {
  const nested =
    data?.error && typeof data.error === 'object' ? data.error.message : undefined;
  return (
    nested ||
    data?.msg ||
    data?.error_description ||
    data?.message ||
    (typeof data?.error === 'string' ? data.error : '') ||
    rawText ||
    ''
  ).trim();
}

function formatTempAuthError(
  status: number,
  data: AuthResponseBody | null,
  rawText: string,
  context: ErrorContext,
  targetEmail = ''
): string {
  const raw = extractRawError(data, rawText);
  const lower = raw.toLowerCase();

  if (
    status === 429 ||
    lower.includes('rate limit') ||
    lower.includes('over_email_send_rate_limit') ||
    lower.includes('over_request_rate_limit') ||
    lower.includes('too many requests')
  ) {
    return 'Too many attempts. Please wait a minute before trying again.';
  }

  if (context === 'password_signin') {
    if (
      lower.includes('invalid login credentials') ||
      lower.includes('invalid_credentials') ||
      lower.includes('invalid email or password') ||
      status === 400
    ) {
      return 'Wrong password or email address. Please check your credentials and try again.';
    }
    if (lower.includes('email not confirmed') || lower.includes('not_confirmed')) {
      return 'Your current email address has not been confirmed yet.';
    }
  }

  if (context === 'request_email_change') {
    if (
      lower.includes('already been registered') ||
      lower.includes('already registered') ||
      lower.includes('already exists') ||
      lower.includes('email_exists') ||
      lower.includes('already in use') ||
      lower.includes('duplicate') ||
      status === 422
    ) {
      return 'This new email address is already in use by another account.';
    }
    if (status === 401 || lower.includes('jwt') || lower.includes('session')) {
      return 'Your temporary verification session expired. Please go back and try again.';
    }
  }

  if (context === 'verify_otp') {
    const emailLabel = targetEmail ? ` for ${targetEmail}` : '';
    if (lower.includes('expired') || lower.includes('otp_expired')) {
      return `The verification code${emailLabel} has expired. Please tap Resend Codes and try again.`;
    }
    if (
      lower.includes('invalid') ||
      lower.includes('token') ||
      lower.includes('otp') ||
      status === 400 ||
      status === 401 ||
      status === 403
    ) {
      return `Wrong or expired verification code${emailLabel}. Please check the code and try again.`;
    }
  }

  return sanitizeFriendlyError(
    raw,
    'Could not complete request right now. Please check your connection and try again.'
  );
}

/**
 * Step 1a: Direct Supabase password sign-in returning an in-memory temporary session only.
 */
export async function signInTempEmailChangeSession(
  currentEmail: string,
  password: string,
  newEmail: string
): Promise<{ ok: true; session: TempEmailChangeSession } | { ok: false; error: string }> {
  const cleanCurrent = currentEmail.trim();
  const cleanNew = newEmail.trim();
  try {
    const res = await gatewayRequest<AuthResponseBody>('/auth/v1/token?grant_type=password', {
      method: 'POST',
      skipAuthHeader: true,
      body: { email: cleanCurrent, password },
    });
    if (!res.ok) {
      return {
        ok: false,
        error: formatTempAuthError(res.status, res.data, res.rawText, 'password_signin'),
      };
    }
    const accessToken = res.data?.access_token?.trim() || '';
    const refreshToken = res.data?.refresh_token?.trim() || '';
    if (!accessToken) {
      return {
        ok: false,
        error: 'Could not start a temporary verification session. Please try again.',
      };
    }
    return {
      ok: true,
      session: {
        accessToken,
        refreshToken,
        currentEmail: cleanCurrent,
        newEmail: cleanNew,
      },
    };
  } catch {
    return {
      ok: false,
      error: 'Network connection bad. Please check your internet connection and try again.',
    };
  }
}

/**
 * Step 1b (and Resend): Request email change using the temporary session only.
 * Mirrors the in-app `PUT /auth/v1/user` logic without reading or writing stored login state.
 * Does NOT update `public.users.email`.
 */
export async function requestTempEmailChange(
  session: TempEmailChangeSession,
  newEmail: string = session.newEmail
): Promise<{ ok: true } | { ok: false; error: string }> {
  try {
    const res = await gatewayRequest<AuthResponseBody>('/auth/v1/user', {
      method: 'PUT',
      accessTokenOverride: session.accessToken,
      body: { email: newEmail.trim() },
    });
    if (!res.ok) {
      return {
        ok: false,
        error: formatTempAuthError(res.status, res.data, res.rawText, 'request_email_change'),
      };
    }
    return { ok: true };
  } catch {
    return {
      ok: false,
      error: 'Network connection bad. Please check your internet connection and try again.',
    };
  }
}

async function verifySingleEmailChangeOtp(
  email: string,
  code: string
): Promise<
  | { ok: true; accessToken?: string; refreshToken?: string; userEmail?: string }
  | { ok: false; error: string }
> {
  try {
    const res = await gatewayRequest<AuthResponseBody>('/auth/v1/verify', {
      method: 'POST',
      skipAuthHeader: true,
      body: {
        type: 'email_change',
        email: email.trim(),
        token: code.trim(),
      },
    });
    if (!res.ok) {
      return {
        ok: false,
        error: formatTempAuthError(res.status, res.data, res.rawText, 'verify_otp', email.trim()),
      };
    }
    const accessToken = res.data?.access_token?.trim() || undefined;
    const refreshToken = res.data?.refresh_token?.trim() || undefined;
    const userEmail =
      res.data?.user?.email?.trim() || res.data?.email?.trim() || undefined;
    return { ok: true, accessToken, refreshToken, userEmail };
  } catch {
    return {
      ok: false,
      error: `Network connection bad while verifying code for ${email.trim()}. Please try again.`,
    };
  }
}

async function fetchTempAuthUserEmail(accessToken: string): Promise<string | null> {
  if (!accessToken) return null;
  try {
    const res = await gatewayRequest<AuthResponseBody>('/auth/v1/user', {
      method: 'GET',
      accessTokenOverride: accessToken,
    });
    if (!res.ok) return null;
    const email = res.data?.email?.trim() || res.data?.user?.email?.trim() || '';
    return email || null;
  } catch {
    return null;
  }
}

/**
 * Step 2: Verify BOTH codes using `type: "email_change"` and the email that received each code,
 * then confirm the auth user's email equals `session.newEmail`.
 */
export async function verifyBothTempEmailChangeCodes(
  session: TempEmailChangeSession,
  currentCode: string,
  newCode: string,
  alreadyVerifiedCurrent: boolean,
  alreadyVerifiedNew: boolean
): Promise<DualVerifyOutcome> {
  let activeSession: TempEmailChangeSession = { ...session };
  let currentVerified = alreadyVerifiedCurrent;
  let newVerified = alreadyVerifiedNew;
  let lastReturnedUserEmail: string | null = null;

  if (!currentVerified) {
    const res = await verifySingleEmailChangeOtp(activeSession.currentEmail, currentCode);
    if (!res.ok) {
      return {
        currentVerified: false,
        newVerified,
        updatedSession: activeSession,
        confirmedAuthEmail: null,
        errorMessage: res.error,
      };
    }
    currentVerified = true;
    if (res.accessToken) {
      activeSession = {
        ...activeSession,
        accessToken: res.accessToken,
        refreshToken: res.refreshToken || activeSession.refreshToken,
      };
    }
    if (res.userEmail) {
      lastReturnedUserEmail = res.userEmail;
    }
  }

  if (!newVerified) {
    const res = await verifySingleEmailChangeOtp(activeSession.newEmail, newCode);
    if (!res.ok) {
      return {
        currentVerified,
        newVerified: false,
        updatedSession: activeSession,
        confirmedAuthEmail: null,
        errorMessage: res.error,
      };
    }
    newVerified = true;
    if (res.accessToken) {
      activeSession = {
        ...activeSession,
        accessToken: res.accessToken,
        refreshToken: res.refreshToken || activeSession.refreshToken,
      };
    }
    if (res.userEmail) {
      lastReturnedUserEmail = res.userEmail;
    }
  }

  const confirmedAuthEmail =
    (await fetchTempAuthUserEmail(activeSession.accessToken)) || lastReturnedUserEmail;
  const matchesNew =
    confirmedAuthEmail?.trim().toLowerCase() === activeSession.newEmail.trim().toLowerCase();

  return {
    currentVerified,
    newVerified,
    updatedSession: activeSession,
    confirmedAuthEmail,
    errorMessage: matchesNew
      ? null
      : `Your verification codes were accepted, but your account email has not updated to ${activeSession.newEmail} yet. Please confirm both codes or resend.`,
  };
}

/**
 * Sign out ONLY the temporary session using local scope (`POST /auth/v1/logout?scope=local`).
 */
export async function signOutTempEmailChangeSessionLocal(
  accessToken?: string | null
): Promise<void> {
  if (!accessToken) return;
  try {
    await gatewayRequest('/auth/v1/logout?scope=local', {
      method: 'POST',
      accessTokenOverride: accessToken,
      body: {},
    });
  } catch {
    // Best-effort cleanup of temporary session
  }
}
