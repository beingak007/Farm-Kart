import { useRef } from 'react';
import { GoogleLogin } from '@react-oauth/google';
import { oauthLogin } from '../api/client';
import { signInWithMicrosoft, msalConfigured } from '../auth/msal';

function GoogleIcon() {
  return (
    <svg viewBox="0 0 48 48" width="20" height="20" aria-hidden="true">
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  );
}

function MicrosoftIcon() {
  return (
    <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
      <rect x="2" y="2" width="9" height="9" fill="#F25022" />
      <rect x="13" y="2" width="9" height="9" fill="#7FBA00" />
      <rect x="2" y="13" width="9" height="9" fill="#00A4EF" />
      <rect x="13" y="13" width="9" height="9" fill="#FFB900" />
    </svg>
  );
}

function MobileIcon() {
  return (
    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
      <rect x="6" y="2" width="12" height="20" rx="2" />
      <line x1="10" y1="18" x2="14" y2="18" />
    </svg>
  );
}

export default function SocialSignIn({
  googleConfigured,
  loading,
  onLoading,
  onSuccess,
  onError,
  onMobileClick,
  onPasswordClick,
}) {
  const googleWrapRef = useRef(null);

  const handleGoogleSuccess = async (credentialResponse) => {
    onLoading(true);
    onError('');
    try {
      const data = await oauthLogin('GOOGLE', { idToken: credentialResponse.credential });
      onSuccess(data);
    } catch (err) {
      onError(err.message);
    } finally {
      onLoading(false);
    }
  };

  const handleMicrosoft = async () => {
    onLoading(true);
    onError('');
    try {
      const accessToken = await signInWithMicrosoft();
      const data = await oauthLogin('MICROSOFT', { accessToken });
      onSuccess(data);
    } catch (err) {
      onError(err.message);
    } finally {
      onLoading(false);
    }
  };

  const triggerGoogle = () => {
    if (!googleConfigured) {
      onError('Google sign-in is not configured. Set VITE_GOOGLE_CLIENT_ID in .env');
      return;
    }
    const googleBtn = googleWrapRef.current?.querySelector('div[role="button"]');
    googleBtn?.click();
  };

  return (
    <div className="social-signin">
      <div className="social-signin-hidden" ref={googleWrapRef} aria-hidden="true">
        {googleConfigured && (
          <GoogleLogin
            onSuccess={handleGoogleSuccess}
            onError={() => onError('Google sign-in was cancelled or failed')}
            useOneTap={false}
            theme="outline"
            size="large"
            width="360"
          />
        )}
      </div>

      <button
        type="button"
        className="btn-social btn-google"
        onClick={triggerGoogle}
        disabled={loading}
      >
        <GoogleIcon />
        Continue with Google
      </button>

      <button
        type="button"
        className="btn-social btn-microsoft"
        onClick={handleMicrosoft}
        disabled={loading || !msalConfigured}
        title={!msalConfigured ? 'Set VITE_MS_CLIENT_ID in .env' : undefined}
      >
        <MicrosoftIcon />
        Continue with Microsoft
      </button>

      <div className="social-divider">
        <span>or</span>
      </div>

      <button
        type="button"
        className="btn-social btn-mobile"
        onClick={onMobileClick}
        disabled={loading}
      >
        <MobileIcon />
        Continue with Mobile Number
      </button>

      <p className="login-existing">
        Already have an account?{' '}
        <button type="button" className="link-btn" onClick={onPasswordClick} disabled={loading}>
          Sign in with username &amp; password
        </button>
      </p>
    </div>
  );
}
