import { UserManager, WebStorageStateStore, type UserManagerSettings } from 'oidc-client-ts';
import { env } from '../config/env';

export function createOidcSettings(): UserManagerSettings {
  return {
    authority: env.VITE_OIDC_AUTHORITY,
    client_id: env.VITE_OIDC_CLIENT_ID,
    redirect_uri: env.VITE_OIDC_REDIRECT_URI,
    post_logout_redirect_uri: env.VITE_OIDC_POST_LOGOUT_REDIRECT_URI,
    response_type: 'code',
    scope: env.VITE_OIDC_SCOPE,
    automaticSilentRenew: true,
    loadUserInfo: true,
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  };
}

let singletonManager: UserManager | null = null;

export function getUserManager(): UserManager {
  if (!singletonManager) {
    singletonManager = new UserManager(createOidcSettings());
  }
  return singletonManager;
}
