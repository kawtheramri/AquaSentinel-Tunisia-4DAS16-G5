import { Injectable, computed, signal } from '@angular/core';

interface TokenResponse {
  access_token: string;
  refresh_token?: string;
  id_token?: string;
  expires_in: number;
}

interface JwtPayload {
  sub?: string;
  preferred_username?: string;
  realm_access?: { roles?: string[] };
  roles?: string[];
  exp?: number;
}

const STORAGE_ACCESS = 'aqs_kc_access_token';
const STORAGE_REFRESH = 'aqs_kc_refresh_token';
const STORAGE_ID = 'aqs_kc_id_token';
const STORAGE_RETURN = 'aqs_kc_return_to';
const STORAGE_VERIFIER = 'aqs_kc_pkce_verifier';
const STORAGE_STATE = 'aqs_kc_pkce_state';

/**
 * Service OAuth2 / OIDC PKCE (S256) pour Keycloak (sans dependance externe).
 * Sans session, le guard ouvre directement la page de login Keycloak
 * (client public `aquasentinel-front`).
 */
@Injectable({ providedIn: 'root' })
export class KeycloakAuthService {
  readonly issuer = 'http://localhost:8180/realms/aquasentinel';
  readonly clientId = 'aquasentinel-front';

  readonly accessToken = signal<string | null>(null);
  readonly username = signal<string | null>(null);
  readonly roles = signal<string[]>([]);
  readonly authenticated = computed(() => this.accessToken() !== null);
  readonly isAdmin = computed(() => this.hasRole('ADMIN'));

  /** Vrai si on revient de Keycloak sans avoir pu ouvrir la session. */
  loginFailed = false;

  private refreshToken: string | null = null;
  private refreshTimer: ReturnType<typeof setTimeout> | null = null;

  private get redirectUri(): string {
    return `${window.location.origin}/`;
  }

  private ready: Promise<void> | null = null;

  /** Lance une seule fois ; le guard attend la fin avant de decider. */
  init(): Promise<void> {
    return (this.ready ??= this.restoreSession());
  }

  private async restoreSession(): Promise<void> {
    const params = new URLSearchParams(window.location.search);
    const code = params.get('code');
    const state = params.get('state');

    if (params.has('error')) {
      this.loginFailed = true;
      window.history.replaceState({}, document.title, window.location.pathname);
      return;
    }

    if (code) {
      const expectedState = sessionStorage.getItem(STORAGE_STATE);
      const verifier = sessionStorage.getItem(STORAGE_VERIFIER);
      sessionStorage.removeItem(STORAGE_STATE);
      sessionStorage.removeItem(STORAGE_VERIFIER);
      // Nettoie ?code=...&state=... de l'URL tout en conservant le hash Angular
      // et revient sur la page demandee avant la connexion
      const returnTo = sessionStorage.getItem(STORAGE_RETURN);
      sessionStorage.removeItem(STORAGE_RETURN);
      const cleanUrl = `${window.location.pathname}${returnTo ? '#' + returnTo : window.location.hash}`;
      window.history.replaceState({}, document.title, cleanUrl);

      if (verifier && (!expectedState || expectedState === state)) {
        await this.exchangeCodeForToken(code, verifier);
      }
      this.loginFailed = !this.authenticated();
      return;
    }

    const storedAccess = sessionStorage.getItem(STORAGE_ACCESS);
    const storedRefresh = sessionStorage.getItem(STORAGE_REFRESH);
    if (storedAccess) {
      const payload = this.decodeJwt(storedAccess);
      const nowSec = Math.floor(Date.now() / 1000);
      if (payload?.exp && payload.exp > nowSec + 15) {
        this.applyTokens(storedAccess, storedRefresh, payload.exp - nowSec);
      } else if (storedRefresh) {
        await this.refresh(storedRefresh);
      } else {
        this.clearSession();
      }
    }
  }

  async login(returnTo?: string): Promise<void> {
    const verifier = this.randomString(64);
    const state = this.randomString(24);
    const challenge = await this.sha256Base64Url(verifier);

    sessionStorage.setItem(STORAGE_VERIFIER, verifier);
    sessionStorage.setItem(STORAGE_STATE, state);
    if (returnTo?.startsWith('/')) {
      sessionStorage.setItem(STORAGE_RETURN, returnTo);
    }

    const url = new URL(`${this.issuer}/protocol/openid-connect/auth`);
    url.searchParams.set('client_id', this.clientId);
    url.searchParams.set('redirect_uri', this.redirectUri);
    url.searchParams.set('response_type', 'code');
    url.searchParams.set('scope', 'openid');
    url.searchParams.set('code_challenge_method', 'S256');
    url.searchParams.set('code_challenge', challenge);
    url.searchParams.set('state', state);

    window.location.assign(url.toString());
  }

  logout(): void {
    const wasAuthenticated = this.authenticated();
    const idToken = sessionStorage.getItem(STORAGE_ID);
    this.clearSession();
    if (wasAuthenticated) {
      const url = new URL(`${this.issuer}/protocol/openid-connect/logout`);
      url.searchParams.set('client_id', this.clientId);
      url.searchParams.set('post_logout_redirect_uri', this.redirectUri);
      if (idToken) {
        url.searchParams.set('id_token_hint', idToken); // evite la page de confirmation de Keycloak
      }
      window.location.assign(url.toString());
    }
  }

  hasRole(role: string): boolean {
    return this.roles().includes(role);
  }

  /** Vrai si aucun role n'est exige, ou si l'utilisateur en a au moins un. */
  hasAnyRole(roles?: string[]): boolean {
    return !roles || roles.some((role) => this.hasRole(role));
  }

  private async exchangeCodeForToken(code: string, verifier: string): Promise<void> {
    try {
      const body = new URLSearchParams({
        grant_type: 'authorization_code',
        client_id: this.clientId,
        code,
        redirect_uri: this.redirectUri,
        code_verifier: verifier,
      });
      const res = await fetch(`${this.issuer}/protocol/openid-connect/token`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: body.toString(),
      });
      if (!res.ok) {
        this.clearSession();
        return;
      }
      const tokens = (await res.json()) as TokenResponse;
      this.saveIdToken(tokens);
      this.applyTokens(tokens.access_token, tokens.refresh_token ?? null, tokens.expires_in);
    } catch {
      this.clearSession();
    }
  }

  private async refresh(refreshToken: string): Promise<void> {
    try {
      const body = new URLSearchParams({
        grant_type: 'refresh_token',
        client_id: this.clientId,
        refresh_token: refreshToken,
      });
      const res = await fetch(`${this.issuer}/protocol/openid-connect/token`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: body.toString(),
      });
      if (!res.ok) {
        this.clearSession();
        return;
      }
      const tokens = (await res.json()) as TokenResponse;
      this.saveIdToken(tokens);
      this.applyTokens(tokens.access_token, tokens.refresh_token ?? refreshToken, tokens.expires_in);
    } catch {
      this.clearSession();
    }
  }

  private saveIdToken(tokens: TokenResponse): void {
    if (tokens.id_token) {
      sessionStorage.setItem(STORAGE_ID, tokens.id_token);
    }
  }

  private applyTokens(accessToken: string, refreshToken: string | null, expiresInSec: number): void {
    const payload = this.decodeJwt(accessToken);
    const roles = new Set<string>();
    payload?.realm_access?.roles?.forEach((r) => roles.add(r));
    payload?.roles?.forEach((r) => roles.add(r));

    this.accessToken.set(accessToken);
    this.refreshToken = refreshToken;
    this.username.set(payload?.preferred_username ?? payload?.sub ?? null);
    this.roles.set([...roles]);

    sessionStorage.setItem(STORAGE_ACCESS, accessToken);
    if (refreshToken) {
      sessionStorage.setItem(STORAGE_REFRESH, refreshToken);
    }

    if (this.refreshTimer) {
      clearTimeout(this.refreshTimer);
    }
    const refreshInMs = Math.max(15_000, (expiresInSec - 30) * 1000);
    if (this.refreshToken) {
      this.refreshTimer = setTimeout(() => {
        if (this.refreshToken) {
          void this.refresh(this.refreshToken);
        }
      }, refreshInMs);
    }
  }

  private clearSession(): void {
    if (this.refreshTimer) {
      clearTimeout(this.refreshTimer);
      this.refreshTimer = null;
    }
    this.accessToken.set(null);
    this.refreshToken = null;
    this.username.set(null);
    this.roles.set([]);
    sessionStorage.removeItem(STORAGE_ACCESS);
    sessionStorage.removeItem(STORAGE_REFRESH);
    sessionStorage.removeItem(STORAGE_ID);
  }

  private decodeJwt(token: string): JwtPayload | null {
    try {
      const part = token.split('.')[1];
      if (!part) return null;
      const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
      const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
      return JSON.parse(atob(padded)) as JwtPayload;
    } catch {
      return null;
    }
  }

  private randomString(length: number): string {
    const bytes = new Uint8Array(length);
    crypto.getRandomValues(bytes);
    return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('').slice(0, length);
  }

  private async sha256Base64Url(input: string): Promise<string> {
    const data = new TextEncoder().encode(input);
    const hash = await crypto.subtle.digest('SHA-256', data);
    const bytes = new Uint8Array(hash);
    let binary = '';
    bytes.forEach((b) => (binary += String.fromCharCode(b)));
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }
}
