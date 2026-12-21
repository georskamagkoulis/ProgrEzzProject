import { useEffect, useState } from "react";

import { ApiError, request } from "../api/client";
import { LoginAnswer } from "../api/types";
import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { Button, Field, Notice, Paragraph, Screen, Title } from "../ui/components";

const CODE_DIGITS = 8;
/** The server sends at most one code a minute; asking sooner would only be ignored. */
export const RESEND_AFTER_MS = 60_000;

type Step = { name: "email" } | { name: "code"; email: string };

/**
 * Signing in with a code from the email: no password to remember or forget. First the email,
 * then the 8 digits that arrive there.
 */
export default function LoginScreen() {
    const [step, setStep] = useState<Step>({ name: "email" });
    return step.name === "email"
        ? <EmailStep onSent={(email) => setStep({ name: "code", email })} />
        : <CodeStep email={step.email} onOtherEmail={() => setStep({ name: "email" })} />;
}

function EmailStep({ onSent }: { onSent: (email: string) => void }) {
    const [email, setEmail] = useState("");
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string>();
    const ready = email.includes("@") && !busy;

    async function send() {
        // The keyboard's "send" key calls this too, without looking at the button.
        if (!ready) {
            return;
        }
        const typed = email.trim();
        setBusy(true);
        setError(undefined);
        try {
            await request("POST", "/api/login/code", { body: { email: typed } });
            onSent(typed);
        } catch (failure) {
            setError(failure instanceof ApiError && failure.status === 400
                ? "Αυτό δεν μοιάζει με email. Έλεγξέ το."
                : failureText(failure));
        } finally {
            setBusy(false);
        }
    }

    return (
        <Screen>
            <Title>Σύνδεση</Title>
            <Paragraph>
                Γράψε το email σου. Θα σου στείλουμε έναν κωδικό με {CODE_DIGITS} ψηφία.
            </Paragraph>
            <Field label="Email" value={email} onChangeText={setEmail} autoCapitalize="none"
                autoCorrect={false} autoComplete="email" keyboardType="email-address"
                textContentType="emailAddress" returnKeyType="send" onSubmitEditing={send}
                error={error} />
            <Button title="Στείλε μου κωδικό" onPress={send} busy={busy}
                disabled={!email.includes("@")} />
        </Screen>
    );
}

function CodeStep({ email, onOtherEmail }: { email: string; onOtherEmail: () => void }) {
    const { signIn } = useSession();
    const [code, setCode] = useState("");
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string>();
    const [notice, setNotice] = useState<string>();
    const [canResend, setCanResend] = useState(false);
    const ready = code.length === CODE_DIGITS && !busy;

    useEffect(() => {
        if (canResend) {
            return undefined;
        }
        const timer = setTimeout(() => setCanResend(true), RESEND_AFTER_MS);
        return () => clearTimeout(timer);
    }, [canResend]);

    async function confirm() {
        if (!ready) {
            return;
        }
        setBusy(true);
        setError(undefined);
        let answer: LoginAnswer;
        try {
            answer = await request<LoginAnswer>("POST", "/api/login", { body: { email, code } });
        } catch (failure) {
            setError(failure instanceof ApiError && failure.signedOut
                ? "Ο κωδικός δεν ισχύει. Έλεγξε τα ψηφία ή ζήτα νέο κωδικό."
                : failureText(failure));
            setBusy(false);
            return;
        }
        try {
            // On success the sign-in screen goes away, so busy stays on: no second press.
            await signIn(answer.token);
        } catch {
            // The code is used up already: only a new one helps.
            setError("Το κινητό δεν μπόρεσε να κρατήσει τη σύνδεση. Ζήτα νέο κωδικό.");
            setBusy(false);
        }
    }

    async function resend() {
        setCanResend(false);
        setError(undefined);
        setNotice(undefined);
        try {
            await request("POST", "/api/login/code", { body: { email } });
            // The server may also send nothing (too many codes today): never promise an email.
            setNotice("Ζητήσαμε νέο κωδικό. Όταν έρθει, ισχύει μόνο ο νεότερος.");
        } catch (failure) {
            setError(failureText(failure));
        }
    }

    return (
        <Screen>
            <Title>Ο κωδικός σου</Title>
            <Paragraph>
                Αν το {email} έχει λογαριασμό, σου στείλαμε κωδικό. Ισχύει 10 λεπτά. Αν δεν
                τον βρίσκεις, κοίτα και στα ανεπιθύμητα.
            </Paragraph>
            <Field label={`Κωδικός (${CODE_DIGITS} ψηφία)`} value={code}
                onChangeText={(text) => setCode(text.replace(/\D/g, "").slice(0, CODE_DIGITS))}
                keyboardType="number-pad" autoComplete="one-time-code"
                textContentType="oneTimeCode" maxLength={CODE_DIGITS} returnKeyType="done"
                onSubmitEditing={confirm} error={error} />
            {notice !== undefined && <Notice>{notice}</Notice>}
            <Button title="Σύνδεση" onPress={confirm} busy={busy}
                disabled={code.length !== CODE_DIGITS} />
            <Button title={canResend ? "Στείλε νέο κωδικό" : "Νέος κωδικός σε ένα λεπτό"}
                onPress={resend} disabled={!canResend} secondary />
            <Button title="Άλλο email" onPress={onOtherEmail} secondary />
        </Screen>
    );
}
