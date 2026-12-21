import Constants from "expo-constants";

/** The port the Spring Boot server listens on during development. */
const DEV_SERVER_PORT = 8080;

/**
 * The address of the server, without a trailing slash.
 *
 * EXPO_PUBLIC_API_URL wins when it is set. During development without it, the server is taken
 * to run on the same computer as Expo, which the phone already reaches over the WiFi: so
 * nothing needs to be set to try the app with Expo Go.
 *
 * A release build talks only over HTTPS, since every request carries the teacher's token.
 */
export function apiUrl(
    configured = process.env.EXPO_PUBLIC_API_URL,
    expoHost = Constants.expoConfig?.hostUri,
    development = __DEV__,
): string {
    // An empty value counts as not set, as it is in a .env file with "EXPO_PUBLIC_API_URL=".
    const url = configured || devUrl(expoHost, development);
    if (!url) {
        throw new Error("EXPO_PUBLIC_API_URL is not set");
    }
    if (!development && !url.startsWith("https://")) {
        throw new Error("A release build needs an https server address");
    }
    return url.replace(/\/+$/, "");
}

function devUrl(expoHost: string | undefined, development: boolean): string | undefined {
    if (!development || expoHost === undefined) {
        return undefined;
    }
    const host = expoHost.split(":")[0];
    return `http://${host}:${DEV_SERVER_PORT}`;
}
