import { useRef, useState } from 'react';
import { useLogin, useForgotPassword, useResetPassword, useRegister } from '../queries/auth';
import {
  loadRememberedUsername,
  loadRememberEnabled,
  saveRememberUsername,
} from '../auth/rememberUsername';
import { ROLES } from '../auth/roles';

/**
 * All account-auth form pieces in one file: password sign-in + forgot/reset
 * (default export), and the shared OtpInput, PasswordInput and RegisterForm
 * (named exports) that LoginPage composes.
 */

/* ── OtpInput ────────────────────────────────────────────────────────────
 * Segmented 6-digit code input: one box per digit, auto-advance, backspace
 * walks left, pasting a whole code fills every box. Reports the joined value
 * through onChange so forms treat it like a single input. */
export function OtpInput({ value = '', onChange, length = 6, autoFocus = false, disabled = false }) {
  const refs = useRef([]);
  const digits = Array.from({ length }, (_, i) => value[i] ?? '');

  const commit = (next) => onChange(next.join('').slice(0, length));

  const handleChange = (i, raw) => {
    const chars = raw.replace(/\D/g, '');
    if (!chars) return;
    const next = [...digits];
    // Typing or pasting several digits spreads them across the boxes.
    for (let k = 0; k < chars.length && i + k < length; k++) next[i + k] = chars[k];
    commit(next);
    refs.current[Math.min(i + chars.length, length - 1)]?.focus();
  };

  const handleKeyDown = (i, e) => {
    if (e.key === 'Backspace') {
      e.preventDefault();
      const next = [...digits];
      if (next[i]) {
        next[i] = '';
        commit(next);
      } else if (i > 0) {
        next[i - 1] = '';
        commit(next);
        refs.current[i - 1]?.focus();
      }
    } else if (e.key === 'ArrowLeft' && i > 0) {
      refs.current[i - 1]?.focus();
    } else if (e.key === 'ArrowRight' && i < length - 1) {
      refs.current[i + 1]?.focus();
    }
  };

  return (
    <div className="otp-input" role="group" aria-label={`${length}-digit code`}>
      {digits.map((d, i) => (
        <input
          key={i}
          ref={(el) => (refs.current[i] = el)}
          type="text"
          inputMode="numeric"
          autoComplete={i === 0 ? 'one-time-code' : 'off'}
          maxLength={length}
          value={d}
          disabled={disabled}
          autoFocus={autoFocus && i === 0}
          aria-label={`Digit ${i + 1}`}
          onChange={(e) => handleChange(i, e.target.value)}
          onKeyDown={(e) => handleKeyDown(i, e)}
          onPaste={(e) => { e.preventDefault(); handleChange(i, e.clipboardData.getData('text')); }}
          onFocus={(e) => e.target.select()}
        />
      ))}
    </div>
  );
}

/* ── PasswordInput ──────────────────────────────────────────────────────── */
function EyeIcon({ off }) {
  return off ? (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <path d="M17.94 17.94A10.5 10.5 0 0 1 12 20C5 20 1 12 1 12a20.2 20.2 0 0 1 5.06-5.94" />
      <path d="M9.9 4.24A10.4 10.4 0 0 1 12 4c7 0 11 8 11 8a20.3 20.3 0 0 1-3.22 4.31" />
      <path d="M14.12 14.12A3 3 0 1 1 9.88 9.88" />
      <line x1="1" y1="1" x2="23" y2="23" />
    </svg>
  ) : (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
      <circle cx="12" cy="12" r="3" />
    </svg>
  );
}

/** Password input with a show/hide toggle. */
export function PasswordInput({ id, value, onChange, placeholder = '••••••••',
                                autoComplete, minLength, required = true, disabled = false }) {
  const [show, setShow] = useState(false);
  return (
    <div className="password-field">
      <input
        id={id}
        type={show ? 'text' : 'password'}
        placeholder={placeholder}
        value={value}
        onChange={onChange}
        autoComplete={autoComplete}
        minLength={minLength}
        required={required}
        disabled={disabled}
      />
      <button
        type="button"
        className="password-toggle"
        onClick={() => setShow((s) => !s)}
        aria-label={show ? 'Hide password' : 'Show password'}
        tabIndex={-1}
      >
        <EyeIcon off={show} />
      </button>
    </div>
  );
}

/* ── RegisterForm ───────────────────────────────────────────────────────── */

/** Account types come from the central ROLES map (auth/roles.js); labels are presentation only. */
const ROLE_OPTIONS = [
  { value: ROLES.BUYER, icon: '🧺', label: 'Buyer', hint: 'Shop fresh produce' },
  { value: ROLES.FARMER, icon: '🌾', label: 'Farmer', hint: 'Sell from my farm' },
  { value: ROLES.YARD_OWNER, icon: '🏪', label: 'Yard owner', hint: 'Buy at my yard' },
  { value: ROLES.WAREHOUSE_OWNER, icon: '🏭', label: 'Warehouse', hint: 'Rent out storage' },
];

/** The "I am joining as" chips — shared by the register form, Google sign-up and OTP sign-up. */
export function RolePicker({ value, onChange, disabled = false }) {
  return (
    <div className="role-picker" role="radiogroup" aria-label="Account type">
      {ROLE_OPTIONS.map((opt) => (
        <button
          key={opt.value}
          type="button"
          role="radio"
          aria-checked={value === opt.value}
          className={`role-chip${value === opt.value ? ' selected' : ''}`}
          onClick={() => onChange(opt.value)}
          disabled={disabled}
        >
          <span className="role-icon" aria-hidden="true">{opt.icon}</span>
          <span className="role-name">{opt.label}</span>
          <span className="role-hint">{opt.hint}</span>
        </button>
      ))}
    </div>
  );
}

export function RegisterForm({ loading, onLoading, onSuccess, onError, onBack, role, onRoleChange }) {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [mobile, setMobile] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const registerMutation = useRegister();

  const handleSubmit = (e) => {
    e.preventDefault();
    if (password !== confirm) {
      onError('Passwords do not match');
      return;
    }
    onLoading(true);
    onError('');
    registerMutation.mutate(
      { name: name.trim(), email: email.trim(), mobile, role, password },
      {
        onSuccess,
        onError: (err) => onError(err.message),
        onSettled: () => onLoading(false),
      }
    );
  };

  return (
    <form className="login-form" onSubmit={handleSubmit}>
      <button type="button" className="mobile-back" onClick={() => onBack('password')}>
        ← Back to login
      </button>

      <div className="form-group">
        <label>I am joining as</label>
        <RolePicker value={role} onChange={onRoleChange} />
      </div>

      <div className="form-group">
        <label htmlFor="reg-name">Full name</label>
        <input id="reg-name" type="text" placeholder="Raj Kumar" value={name}
               onChange={(e) => setName(e.target.value)} required maxLength={255} autoComplete="name" />
      </div>

      <div className="form-row-2">
        <div className="form-group">
          <label htmlFor="reg-email">Email</label>
          <input id="reg-email" type="email" placeholder="raj@example.com" value={email}
                 onChange={(e) => setEmail(e.target.value)} required autoComplete="email" />
        </div>
        <div className="form-group">
          <label htmlFor="reg-mobile">Mobile</label>
          <input id="reg-mobile" type="tel" placeholder="9876543210" value={mobile}
                 onChange={(e) => setMobile(e.target.value.replace(/\D/g, '').slice(0, 10))}
                 required pattern="[6-9][0-9]{9}" title="10-digit Indian mobile number"
                 autoComplete="tel-national" />
        </div>
      </div>

      <div className="form-row-2">
        <div className="form-group">
          <label htmlFor="reg-password">Password</label>
          <PasswordInput id="reg-password" value={password} onChange={(e) => setPassword(e.target.value)}
                         placeholder="Min 8 characters" minLength={8} autoComplete="new-password" />
        </div>
        <div className="form-group">
          <label htmlFor="reg-confirm">Confirm</label>
          <PasswordInput id="reg-confirm" value={confirm} onChange={(e) => setConfirm(e.target.value)}
                         placeholder="Repeat password" minLength={8} autoComplete="new-password" />
        </div>
      </div>

      <button type="submit" className="btn-primary btn-block" disabled={loading}>
        {loading ? 'Creating account…' : 'Create account'}
      </button>

      <p className="auth-terms">
        By continuing you agree to fair-use of the marketplace. OTP verification
        runs on your mobile number.
      </p>
    </form>
  );
}

/* ── AccountLoginForm (password sign-in + forgot/reset) ─────────────────── */
export default function AccountLoginForm({
  mode,
  loading,
  onLoading,
  onSuccess,
  onError,
  onForgotClick,
  onBack,
  formFieldsRef,
}) {
  const [username, setUsername] = useState(loadRememberedUsername);
  const [password, setPassword] = useState('');
  const [remember, setRemember] = useState(loadRememberEnabled);
  const [resetSent, setResetSent] = useState(false);
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const loginMutation = useLogin();
  const forgotMutation = useForgotPassword();
  const resetMutation = useResetPassword();

  const handleLogin = (e) => {
    e.preventDefault();
    onLoading(true);
    onError('');
    setSuccessMsg('');
    loginMutation.mutate(
      { username: username.trim(), password },
      {
        onSuccess: (data) => {
          saveRememberUsername(username.trim(), remember);
          onSuccess(data);
        },
        onError: (err) => onError(err.message),
        onSettled: () => onLoading(false),
      }
    );
  };

  const handleForgotSubmit = (e) => {
    e.preventDefault();
    onLoading(true);
    onError('');
    setSuccessMsg('');
    forgotMutation.mutate(username.trim(), {
      onSuccess: (result) => {
        setResetSent(true);
        setSuccessMsg(result.message || 'Reset code sent if account exists.');
      },
      onError: (err) => onError(err.message),
      onSettled: () => onLoading(false),
    });
  };

  const handleResetSubmit = (e) => {
    e.preventDefault();
    if (newPassword !== confirmPassword) {
      onError('Passwords do not match');
      return;
    }
    onLoading(true);
    onError('');
    setSuccessMsg('');
    resetMutation.mutate(
      { username: username.trim(), otp, newPassword },
      {
        onSuccess: (result) => {
          setSuccessMsg(result.message || 'Password updated.');
          setTimeout(() => onBack('password'), 1200);
        },
        onError: (err) => onError(err.message),
        onSettled: () => onLoading(false),
      }
    );
  };

  if (mode === 'forgot') {
    return (
      <form className="login-form" onSubmit={resetSent ? handleResetSubmit : handleForgotSubmit}>
        <button type="button" className="mobile-back" onClick={() => onBack('password')}>
          ← Back to sign in
        </button>

        {successMsg && !resetSent && <div className="success-banner">{successMsg}</div>}

        <div className="form-group" ref={(el) => (formFieldsRef.current[0] = el)}>
          <label htmlFor="reset-username">Username or email</label>
          <input
            id="reset-username"
            type="text"
            placeholder="farmer@example.com"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            required
            disabled={resetSent}
            autoComplete="username"
          />
        </div>

        {resetSent && (
          <>
            <div className="form-group" ref={(el) => (formFieldsRef.current[1] = el)}>
              <label>Reset code</label>
              <OtpInput value={otp} onChange={setOtp} autoFocus />
              <p className="login-hint">Check backend logs for reset code in dev mode</p>
            </div>
            <div className="form-group" ref={(el) => (formFieldsRef.current[2] = el)}>
              <label htmlFor="new-password">New password</label>
              <PasswordInput
                id="new-password"
                placeholder="At least 6 characters"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                minLength={6}
                autoComplete="new-password"
              />
            </div>
            <div className="form-group" ref={(el) => (formFieldsRef.current[3] = el)}>
              <label htmlFor="confirm-password">Confirm password</label>
              <PasswordInput
                id="confirm-password"
                placeholder="Re-enter password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                minLength={6}
                autoComplete="new-password"
              />
            </div>
          </>
        )}

        {successMsg && resetSent && <div className="success-banner">{successMsg}</div>}

        <div ref={(el) => (formFieldsRef.current[resetSent ? 4 : 1] = el)}>
          <button type="submit" className="btn-primary btn-block" disabled={loading}>
            {loading
              ? 'Please wait…'
              : resetSent
                ? 'Update password'
                : 'Send reset code'}
          </button>
        </div>
      </form>
    );
  }

  return (
    <form className="login-form" onSubmit={handleLogin}>
      <div className="form-group" ref={(el) => (formFieldsRef.current[0] = el)}>
        <label htmlFor="username">Username or email</label>
        <input
          id="username"
          type="text"
          placeholder="farmer@example.com"
          value={username}
          onChange={(e) => setUsername(e.target.value)}
          required
          autoComplete="username"
        />
      </div>

      <div className="form-group" ref={(el) => (formFieldsRef.current[1] = el)}>
        <label htmlFor="password">Password</label>
        <PasswordInput
          id="password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          autoComplete="current-password"
        />
      </div>

      <div className="login-form-row" ref={(el) => (formFieldsRef.current[2] = el)}>
        <label className="remember-label">
          <input
            type="checkbox"
            checked={remember}
            onChange={(e) => setRemember(e.target.checked)}
          />
          Remember username
        </label>
        <button type="button" className="link-btn" onClick={onForgotClick}>
          Forgot password?
        </button>
      </div>

      <div ref={(el) => (formFieldsRef.current[3] = el)}>
        <button type="submit" className="btn-primary btn-block" disabled={loading}>
          {loading ? 'Signing in…' : 'Sign in'}
        </button>
      </div>
    </form>
  );
}
