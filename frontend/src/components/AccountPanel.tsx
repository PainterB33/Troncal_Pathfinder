import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { api, ApiError, type Account, type Favorite, type RouteRequest } from '../api/client';

interface AccountPanelProps {
  language: 'es' | 'en';
  origin: { id: number; name: string } | null;
  destination: { id: number; name: string } | null;
  algorithm: RouteRequest['algorithm'];
  canSaveRoute: boolean;
  onLoadFavorite: (favorite: Favorite) => void;
}

type AuthMode = 'login' | 'register';

export default function AccountPanel({ language, origin, destination, algorithm, canSaveRoute, onLoadFavorite }: AccountPanelProps) {
  const { t } = useTranslation();
  const [account, setAccount] = useState<Account | null>(null);
  const [checkingAccount, setCheckingAccount] = useState(true);
  const [mode, setMode] = useState<AuthMode | null>(null);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [pending, setPending] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [favorites, setFavorites] = useState<Favorite[]>([]);
  const [favoritesLoading, setFavoritesLoading] = useState(false);
  const [favoritesError, setFavoritesError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    api.me().then((result) => { if (active) setAccount(result); })
      .catch(() => { if (active) setAccount({ authenticated: false, id: null, email: null, lang: null }); })
      .finally(() => { if (active) setCheckingAccount(false); });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    if (!account?.authenticated) {
      setFavorites([]);
      setFavoritesLoading(false);
      return;
    }
    let active = true;
    setFavoritesLoading(true);
    api.favorites()
      .then((result) => { if (active) { setFavorites(result); setFavoritesError(null); } })
      .catch(() => { if (active) setFavoritesError('favoritesLoadError'); })
      .finally(() => { if (active) setFavoritesLoading(false); });
    return () => { active = false; };
  }, [account?.authenticated]);

  function getAuthError(error: unknown): string {
    if (error instanceof ApiError && error.code === 'EMAIL_TAKEN') return 'emailTaken';
    if (error instanceof ApiError && error.code === 'INVALID_CREDENTIALS') return 'invalidCredentials';
    if (error instanceof ApiError && error.code === 'INVALID_REQUEST') {
      return mode === 'register' && password.length < 8 ? 'passwordTooShort' : 'invalidAuthInput';
    }
    return 'accountConnectionError';
  }

  async function submitAuth(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!mode) return;
    setPending(true);
    setFormError(null);
    setNotice(null);
    try {
      const result = mode === 'register'
        ? await api.register(email.trim(), password, language)
        : await api.login(email.trim(), password);
      setAccount(result);
      setPassword('');
      setMode(null);
      setNotice(mode === 'register' ? 'accountCreated' : 'loginComplete');
    } catch (error) {
      setFormError(getAuthError(error));
    } finally {
      setPending(false);
    }
  }

  async function logout() {
    setPending(true);
    setNotice(null);
    setFormError(null);
    try {
      await api.logout();
      setAccount({ authenticated: false, id: null, email: null, lang: null });
      setMode(null);
      setNotice('logoutComplete');
    } catch {
      setFormError('accountConnectionError');
    } finally {
      setPending(false);
    }
  }

  async function saveRoute() {
    if (!origin || !destination || !canSaveRoute) return;
    setPending(true);
    setNotice(null);
    setFavoritesError(null);
    try {
      const favorite = await api.saveFavorite(origin.id, destination.id, algorithm);
      setFavorites((current) => [favorite, ...current.filter((item) => item.id !== favorite.id)]);
      setNotice('favoriteSaved');
    } catch {
      setFavoritesError('favoriteSaveError');
    } finally {
      setPending(false);
    }
  }

  async function deleteFavorite(id: number) {
    setFavoritesError(null);
    try {
      await api.deleteFavorite(id);
      setFavorites((current) => current.filter((favorite) => favorite.id !== id));
    } catch {
      setFavoritesError('favoriteDeleteError');
    }
  }

  const authenticated = account?.authenticated === true;

  return (
    <section className="account-panel" aria-labelledby="account-title">
      <div className="account-panel__heading">
        <div>
          <p className="account-panel__eyebrow">{t('accountEyebrow')}</p>
          <h2 id="account-title">{authenticated ? t('accountTitle') : t('saveRoutes')}</h2>
        </div>
        {authenticated && <span className="account-panel__email">{account.email}</span>}
      </div>

      {checkingAccount ? <p className="account-panel__muted" role="status">{t('checkingAccount')}</p> : authenticated ? (
        <>
          <div className="account-panel__actions">
            <button type="button" className="account-action account-action--primary" onClick={() => void saveRoute()} disabled={!canSaveRoute || pending}>
              {t('saveCurrentRoute')}
            </button>
            <button type="button" className="account-action" onClick={() => void logout()} disabled={pending}>{t('logout')}</button>
          </div>
          {!canSaveRoute && <p className="account-panel__muted">{t('calculateBeforeSave')}</p>}
          <h3 className="account-panel__list-title">{t('myFavorites')} <span>{favorites.length}</span></h3>
          {favoritesError && <p className="account-panel__error" role="alert">{t(favoritesError)}</p>}
          {favoritesLoading ? <p className="account-panel__muted" role="status">{t('favoritesLoading')}</p> : favorites.length === 0 ? <p className="account-panel__muted">{t('favoritesEmpty')}</p> : (
            <ul className="favorites-list">
              {favorites.map((favorite) => (
                <li key={favorite.id}>
                  <div className="favorites-list__route">
                    <strong>{favorite.origin.name}</strong><span aria-hidden="true">—</span><strong>{favorite.destination.name}</strong>
                    <small>{t(`algorithm${favorite.algorithm === 'BFS' ? 'Bfs' : favorite.algorithm === 'DIJKSTRA' ? 'Dijkstra' : 'Astar'}`)}</small>
                  </div>
                  <div className="favorites-list__actions">
                    <button type="button" onClick={() => onLoadFavorite(favorite)}>{t('useFavorite')}</button>
                    <button type="button" aria-label={t('deleteFavorite', { route: `${favorite.origin.name} — ${favorite.destination.name}` })} onClick={() => void deleteFavorite(favorite.id)}>{t('delete')}</button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </>
      ) : (
        <>
          <p className="account-panel__muted">{t('guestFavoritesHint')}</p>
          <div className="account-panel__actions">
            <button type="button" className="account-action account-action--primary" onClick={() => { setMode('login'); setFormError(null); }}>{t('login')}</button>
            <button type="button" className="account-action" onClick={() => { setMode('register'); setFormError(null); }}>{t('register')}</button>
          </div>
          {mode && (
            <form className="account-form" onSubmit={submitAuth}>
              <h3>{t(mode === 'register' ? 'registerTitle' : 'loginTitle')}</h3>
              <label>
                <span>{t('email')}</span>
                <input type="email" autoComplete="username" required maxLength={254} value={email} onChange={(event) => setEmail(event.currentTarget.value)} />
              </label>
              <label>
                <span>{t('password')}</span>
                <input type="password" autoComplete={mode === 'register' ? 'new-password' : 'current-password'} required minLength={mode === 'register' ? 8 : 1} value={password} onChange={(event) => setPassword(event.currentTarget.value)} />
                {mode === 'register' && <small>{t('passwordRule')}</small>}
              </label>
              {formError && <p className="account-panel__error" role="alert">{t(formError)}</p>}
              <div className="account-panel__actions">
                <button type="submit" className="account-action account-action--primary" disabled={pending}>{t(pending ? 'sending' : mode === 'register' ? 'register' : 'login')}</button>
                <button type="button" className="account-action" onClick={() => { setMode(null); setFormError(null); }}>{t('cancel')}</button>
              </div>
            </form>
          )}
        </>
      )}
      {formError && authenticated && <p className="account-panel__error" role="alert">{t(formError)}</p>}
      {notice && <p className="account-panel__notice" role="status">{t(notice)}</p>}
    </section>
  );
}
