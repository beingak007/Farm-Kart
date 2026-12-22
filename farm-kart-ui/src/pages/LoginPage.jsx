import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import gsap from 'gsap';
import { sendOtp, verifyOtp } from '../api/client';
import { useAuth } from '../context/AuthContext';
import SocialSignIn from '../components/SocialSignIn';
import AccountLoginForm from '../components/AccountLoginForm';
import '../styles/login.css';

const googleConfigured = Boolean(import.meta.env.VITE_GOOGLE_CLIENT_ID);

export default function LoginPage() {
  const navigate = useNavigate();
  const { loginSuccess, isAuthenticated } = useAuth();
  const [mode, setMode] = useState('social');
  const [mobile, setMobile] = useState('');
  const [otp, setOtp] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const pageRef = useRef(null);
  const cardRef = useRef(null);
  const formFieldsRef = useRef([]);
  const socialRef = useRef(null);

  useEffect(() => {
    if (isAuthenticated) {
      navigate('/', { replace: true });
    }
  }, [isAuthenticated, navigate]);

  useEffect(() => {
    const ctx = gsap.context(() => {
      gsap.from(cardRef.current, {
        y: 30,
        opacity: 0,
        duration: 0.8,
        ease: 'power3.out',
      });
    }, pageRef);

    return () => ctx.revert();
  }, []);

  useEffect(() => {
    const targets =
      mode === 'social'
        ? socialRef.current?.querySelectorAll('.btn-social, .login-existing')
        : formFieldsRef.current.filter(Boolean);

    if (targets?.length) {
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
      scale: 0.95,
      opacity: 0,
      y: -20,
      duration: 0.4,
      ease: 'power2.in',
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

  const handleSendOtp = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await sendOtp(mobile);
      setOtpSent(true);
    } catch (err) {
      setError(err.message);
      shakeCard();
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const data = await verifyOtp(mobile, otp);
      completeLogin(data);
    } catch (err) {
      setError(err.message);
      shakeCard();
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-page" ref={pageRef}>
      <section className="login-panel">
        <div className="login-card" ref={cardRef}>
          <h2>Welcome back</h2>
          <p className="login-subtitle">Sign in to buy and sell fresh produce</p>

          {error && <div className="error-banner">{error}</div>}

          <div className="login-panel-body">
            {mode === 'social' ? (
              <div ref={socialRef}>
                <SocialSignIn
                  googleConfigured={googleConfigured}
                  loading={loading}
                  onLoading={setLoading}
                  onSuccess={completeLogin}
                  onError={(msg) => {
                    setError(msg);
                    if (msg) shakeCard();
                  }}
                  onMobileClick={() => switchMode('mobile')}
                  onPasswordClick={() => switchMode('password')}
                />
              </div>
            ) : mode === 'mobile' ? (
              <form className="login-form" onSubmit={otpSent ? handleVerifyOtp : handleSendOtp}>
                <button
                  type="button"
                  className="mobile-back"
                  onClick={() => switchMode('social')}
                >
                  ← Back to sign-in options
                </button>
                <div className="form-group" ref={(el) => (formFieldsRef.current[0] = el)}>
                  <label htmlFor="mobile">Mobile number</label>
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
                  />
                </div>
                {otpSent && (
                  <div className="form-group" ref={(el) => (formFieldsRef.current[1] = el)}>
                    <label htmlFor="otp">OTP</label>
                    <input
                      id="otp"
                      type="text"
                      inputMode="numeric"
                      placeholder="6-digit OTP"
                      maxLength={6}
                      value={otp}
                      onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      required
                    />
                    <p className="login-hint">OTP sent to your mobile. Valid for 5 minutes.</p>
                  </div>
                )}
                <div ref={(el) => (formFieldsRef.current[2] = el)}>
                  <button type="submit" className="btn-primary" disabled={loading}>
                    {loading ? 'Please wait…' : otpSent ? 'Verify & sign in' : 'Send OTP'}
                  </button>
                </div>
              </form>
            ) : (
              <AccountLoginForm
                key={mode}
                mode={mode}
                loading={loading}
                onLoading={setLoading}
                onSuccess={completeLogin}
                onError={(msg) => {
                  setError(msg);
                  if (msg) shakeCard();
                }}
                onForgotClick={() => switchMode('forgot')}
                onBack={(target) => switchMode(target)}
                formFieldsRef={formFieldsRef}
              />
            )}
          </div>
        </div>
      </section>
    </div>
  );
}
