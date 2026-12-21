# mobile

The teacher's app: React Native with Expo (SDK 58), TypeScript, for iOS and Android. It calls
the Spring Boot API in `../backend/`.

## Try it on your phone

1. Install **Expo Go** from the App Store or Google Play.
2. Start the server on the computer, in `backend/`:
   `mvn spring-boot:run "-Dspring-boot.run.profiles=dev"`
3. Start the app, in `mobile/` (the first time, `npm ci` before):
   `npx expo start`
4. Scan the QR code with the phone's camera (iPhone) or with Expo Go (Android). The phone
   and the computer must be on the same WiFi. Windows may ask to let Java through its
   firewall: allow it on private networks, or the phone cannot reach port 8080.
5. Sign in as the dev teacher, `dev.teacher@example.com`: the code is written in the server's log
   ("Sign-in code (dev only)").

The app finds the server by itself during development: the same computer as Expo, port 8080.
To use another server, set `EXPO_PUBLIC_API_URL`, for example in `mobile/.env.local` (never
committed). A release build accepts only an `https` address.

## Checks

`npm run check` runs what the CI runs: `tsc` (types), `expo lint` (ESLint) and Jest.

## Where things are

- `app/`: one file per screen, as expo-router reads them; `_layout.tsx` lets in only a
  signed-in teacher.
- `src/api/`: requests to the server and the shapes of its answers.
- `src/auth/`: the token, kept in the Keychain or the Android Keystore.
- `src/screens/`: the screens themselves; `src/ui/`: buttons, fields, sizes and colours.
- `__tests__/`: tests; `testing/`: helpers for them, such as a fake server.
