import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import gsap from 'gsap';
import { useSendOtp, useVerifyOtp } from '../queries/auth';
import { useAuth } from '../context/AuthContext';
import SocialSignIn from '../components/SocialSignIn';
import AccountLoginForm, { OtpInput, RegisterForm, RolePicker } from '../components/AccountLoginForm';
import { ROLES } from '../auth/roles';
import '../styles/login.css';

const googleConfigured = Boolean(import.meta.env.VITE_GOOGLE_CLIENT_ID);

const HEADINGS = {
  password: ['Welcome back', 'Enter your account details to login'],
  mobile: ['Login with OTP', 'We will text a 6-digit code to your mobile'],
  forgot: ['Reset password', 'We will send a reset code to your account'],
  register: ['Create your account', 'India ka kisan market — join in a minute'],
};

export default function LoginPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { loginSuccess, isAuthenticated } = useAuth();
  const [mode, setMode] = useState(() =>
    searchParams.get('mode') === 'register' ? 'register' : 'password');
  const [mobile, setMobile] = useState('');
  const [otp, setOtp] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  // Account type for first-time signups — shared by register, Google and OTP flows.
  const [role, setRole] = useState(ROLES.BUYER);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const pageRef = useRef(null);
  const cardRef = useRef(null);
  const formFieldsRef = useRef([]);

  useEffect(() => {
    if (isAuthenticated) {
      navigate('/', { replace: true });
    }
  }, [isAuthenticated, navigate]);

  useEffect(() => {
    const ctx = gsap.context(() => {
      gsap.from('.auth-brand-body > *', {
        x: -24, opacity: 0, duration: 0.7, stagger: 0.09, ease: 'power3.out',
      });
      gsap.from(cardRef.current, {
        y: 30, opacity: 0, duration: 0.8, ease: 'power3.out',
      });
    }, pageRef);

    return () => ctx.revert();
  }, []);

  useEffect(() => {
    const targets = formFieldsRef.current.filter(Boolean);
    if (targets.length) {
      gsap.fromTo(
        targets,
        { y: 24, opacity: 0 },
        { y: 0, opacity: 1, duration: 0.45, stagger: 0.08, ease: 'power2.out' }
      );
    }
  }, [mode, otpSent]);

  const completeLogin = (data) => {
    loginSuccess(data);
    gsap.to(cardRef.current, {
      scale: 0.95, opacity: 0, y: -20, duration: 0.4, ease: 'power2.in',
      onComplete: () => navigate('/'),
    });
  };

  const shakeCard = () => {
    gsap.fromTo(
      cardRef.current,
      { x: 0 },
      { x: -10, duration: 0.07, repeat: 5, yoyo: true, ease: 'power1.inOut' }
    );
  };

  const switchMode = (next) => {
    const panel = cardRef.current?.querySelector('.login-panel-body');
    formFieldsRef.current = [];
    if (!panel) {
      setMode(next);
      setError('');
      setOtpSent(false);
      return;
    }
    gsap
      .timeline()
      .to(panel, { opacity: 0, y: 12, duration: 0.18, ease: 'power2.in' })
      .call(() => {
        setMode(next);
        setError('');
        setOtpSent(false);
      })
      .fromTo(panel, { opacity: 0, y: -12 }, { opacity: 1, y: 0, duration: 0.32, ease: 'power2.out' });
  };

  const sendOtpMutation = useSendOtp();
  const verifyOtpMutation = useVerifyOtp();

  const handleSendOtp = (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    sendOtpMutation.mutate(mobile, {
      onSuccess: () => {
        setOtpSent(true);
        setOtp('');
      },
      onError: (err) => {
        setError(err.message);
        shakeCard();
      },
      onSettled: () => setLoading(false),
    });
  };

  const handleVerifyOtp = (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    verifyOtpMutation.mutate(
      { mobile, otp, role },
      {
        onSuccess: completeLogin,
        onError: (err) => {
          setError(err.message);
          shakeCard();
        },
        onSettled: () => setLoading(false),
      }
    );
  };

  const onFormError = (msg) => {
    setError(msg);
    if (msg) shakeCard();
  };

  const [heading, subtitle] = HEADINGS[mode] ?? HEADINGS.password;

  return (
    <div className="login-page" ref={pageRef}>
      {/* ── Brand panel ─────────────────────────────────────────────── */}
      <aside className="auth-brand">
        <Link to="/" className="auth-logo">
          <span className="auth-logo-mark" aria-hidden="true">🌾</span>
          Farm <em>Kart</em>
        </Link>
        <div className="auth-brand-body">
          <h1>India ka kisan <span className="accent">market</span></h1>
          <p className="auth-brand-sub">Farm se mandi tak — fair price, seedha sauda.</p>
          <ul className="auth-points">
            <li>
              <span className="auth-point-icon" aria-hidden="true">🚜</span>
              <div><strong>Sell direct from the farm</strong><small>No middlemen — your crop, your price</small></div>
            </li>
            <li>
              <span className="auth-point-icon" aria-hidden="true">📈</span>
              <div><strong>Live mandi prices</strong><small>AGMARKNET rates, district-wise, every day</small></div>
            </li>
            <li>
              <span className="auth-point-icon" aria-hidden="true">🏭</span>
              <div><strong>Verified storage nearby</strong><small>Book warehouse space before harvest</small></div>
            </li>
          </ul>
        </div>
        <p className="auth-brand-foot">Browsing is free — login starts where the action starts.</p>
      </aside>

      {/* ── Auth card ───────────────────────────────────────────────── */}
      <section className="login-panel">
        <div className="login-card" ref={cardRef}>
          <Link to="/" className="auth-logo auth-logo-compact">
            <span className="auth-logo-mark" aria-hidden="true">🌾</span>
            Farm <em>Kart</em>
          </Link>
          <h2>{heading}</h2>
          <p className="login-subtitle">{subtitle}</p>

          {error && <div className="error-banner">{error}</div>}

          <div className="login-panel-body">
            {mode === 'mobile' ? (
              <form className="login-form" onSubmit={otpSent ? handleVerifyOtp : handleSendOtp}>
                <button type="button" className="mobile-back" onClick={() => switchMode('password')}>
                  ← Back to login
                </button>
                <div className="form-group" ref={(el) => (formFieldsRef.current[0] = el)}>
                  <label htmlFor="mobile">Mobile number</label>
                  <div className="tel-field">
                    <span className="tel-prefix">+91</span>
                    <input
                      id="mobile"
                      type="tel"
                      placeholder="9876543210"
                      value={mobile}
                      onChange={(e) => setMobile(e.target.value.replace(/\D/g, '').slice(0, 10))}
                      required
                      disabled={otpSent}
                      pattern="[6-9][0-9]{9}"
                      title="Enter a valid 10-digit Indian mobile number"
                      autoComplete="tel-national"
                    />
                  </div>
                </div>
                {otpSent && (
                  <div className="form-group" ref={(el) => (formFieldsRef.current[1] = el)}>
                    <label>Enter the 6-digit code</label>
                    <OtpInput value={otp} onChange={setOtp} autoFocus />
                    <p className="login-hint">
                      OTP sent to +91 {mobile}. Valid for 5 minutes.{' '}
                      <button type="button" className="link-btn" onClick={handleSendOtp} disabled={loading}>
                        Resend
                      </button>
                    </p>
                  </div>
                )}
                <div className="form-group" ref={(el) => (formFieldsRef.current[2] = el)}>
                  <label>New here? I am joining as</label>
                  <RolePicker value={role} onChange={setRole} />
                  <p className="login-hint">First time only — an existing account keeps its saved role.</p>
                </div>
                <div ref={(el) => (formFieldsRef.current[3] = el)}>
                  <button type="submit" className="btn-primary btn-block"
                          disabled={loading || (otpSent && otp.length < 6)}>
                    {loading ? 'Please wait…' : otpSent ? 'Verify & sign in' : 'Send OTP'}
                  </button>
                </div>
              </form>
            ) : mode === 'register' ? (
              <>
                <RegisterForm
                  loading={loading}
                  onLoading={setLoading}
                  onSuccess={completeLogin}
                  onError={onFormError}
                  onBack={(target) => switchMode(target)}
                  role={role}
                  onRoleChange={setRole}
                />
                {/* Google/Microsoft sign-up joins with the role chosen above. */}
                <SocialSignIn
                  googleConfigured={googleConfigured}
                  loading={loading}
                  onLoading={setLoading}
                  onSuccess={completeLogin}
                  onError={onFormError}
                  role={role}
                  dividerLabel="Or sign up with"
                />
              </>
            ) : (
              <>
                <AccountLoginForm
                  key={mode}
                  mode={mode}
                  loading={loading}
                  onLoading={setLoading}
                  onSuccess={completeLogin}
                  onError={onFormError}
                  onForgotClick={() => switchMode('forgot')}
                  onBack={(target) => switchMode(target)}
                  formFieldsRef={formFieldsRef}
                />
                {mode === 'password' && (
                  <>
                    <p className="auth-otp-link">
                      <button type="button" className="link-btn" onClick={() => switchMode('mobile')}>
                        Login with OTP
                      </button>
                    </p>
                    <p className="login-existing">
                      Don&apos;t have an account?{' '}
                      <button type="button" className="link-btn" onClick={() => switchMode('register')}>
                        Sign Up
                      </button>
                    </p>
                    <SocialSignIn
                      googleConfigured={googleConfigured}
                      loading={loading}
                      onLoading={setLoading}
                      onSuccess={completeLogin}
                      onError={onFormError}
                    />
                  </>
                )}
              </>
            )}
          </div>

          {mode === 'register' && (
            <p className="auth-switch">
              Already have an account?{' '}
              <button type="button" className="link-btn" onClick={() => switchMode('password')}>Sign in</button>
            </p>
          )}
        </div>
      </section>
    </div>
  );
}
