import * as SecureStore from "expo-secure-store";

const KEY = "teacher-session-token";

// The token opens every student's data: kept in the iPhone's Keychain or the Android Keystore,
// never in plain storage, and only while the phone is unlocked.
const OPTIONS: SecureStore.SecureStoreOptions = {
    keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
};

/** The saved token, or null if the teacher is not signed in on this phone. */
export function loadToken(): Promise<string | null> {
    return SecureStore.getItemAsync(KEY, OPTIONS);
}

export function saveToken(token: string): Promise<void> {
    return SecureStore.setItemAsync(KEY, token, OPTIONS);
}

export function deleteToken(): Promise<void> {
    return SecureStore.deleteItemAsync(KEY, OPTIONS);
}
