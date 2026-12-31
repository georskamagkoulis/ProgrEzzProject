import {
    createContext, ReactNode, useCallback, useContext, useEffect, useMemo, useRef, useState,
} from "react";

import { ApiError, request, requestFile } from "../api/client";
import { deleteToken, loadToken, saveToken } from "./tokenStore";

type Method = Parameters<typeof request>[0];

interface Session {
    /** True until the saved token has been read at start. */
    loading: boolean;
    signedIn: boolean;
    signIn(token: string): Promise<void>;
    /** Forgets the token on this phone; the server is told by the caller, if it should be. */
    signOut(): Promise<void>;
    /**
     * Sends a request with the teacher's token. A 401 means the token no longer works (signed
     * out on another device, or unused for 60 days): the phone forgets it, and the app goes
     * back to the sign-in screen. timeoutMs is for work that takes the server longer, or
     * shorter, than most.
     */
    call<T>(method: Method, path: string, body?: unknown, timeoutMs?: number): Promise<T>;
    /** Reads a file of the server with the teacher's token; a 401 signs out as in call(). */
    download(path: string): Promise<Uint8Array>;
}

const SessionContext = createContext<Session | null>(null);

/** Keeps the teacher's token for the whole app; the screens never see it. */
export function SessionProvider({ children }: { children: ReactNode }) {
    const [token, setToken] = useState<string | null>(null);
    const [loading, setLoading] = useState(true);
    // The token of right now, for answers that arrive after it changed.
    const current = useRef<string | null>(null);
    const remember = useCallback((newToken: string | null) => {
        current.current = newToken;
        setToken(newToken);
    }, []);

    useEffect(() => {
        loadToken()
            .then(remember)
            // A phone that cannot read its Keychain simply asks to sign in again.
            .catch(() => remember(null))
            .finally(() => setLoading(false));
    }, [remember]);

    const signIn = useCallback(async (newToken: string) => {
        await saveToken(newToken);
        remember(newToken);
    }, [remember]);

    const signOut = useCallback(async () => {
        remember(null);
        await deleteToken();
    }, [remember]);

    const withToken = useCallback(async <T,>(send: (token?: string) => Promise<T>) => {
        try {
            return await send(token ?? undefined);
        } catch (error) {
            // A late 401 for an old token must not sign out a newer one.
            if (error instanceof ApiError && error.signedOut && current.current === token) {
                await signOut();
            }
            throw error;
        }
    }, [token, signOut]);

    const call = useCallback(<T,>(method: Method, path: string, body?: unknown,
        timeoutMs?: number) => withToken((sent) =>
            request<T>(method, path, { body, token: sent, timeoutMs })), [withToken]);

    const download = useCallback((path: string) =>
        withToken((sent) => requestFile(path, { token: sent })), [withToken]);

    const session = useMemo<Session>(() => ({
        loading, signedIn: token !== null, signIn, signOut, call, download,
    }), [loading, token, signIn, signOut, call, download]);

    return <SessionContext.Provider value={session}>{children}</SessionContext.Provider>;
}

export function useSession(): Session {
    const session = useContext(SessionContext);
    if (session === null) {
        throw new Error("useSession outside SessionProvider");
    }
    return session;
}
