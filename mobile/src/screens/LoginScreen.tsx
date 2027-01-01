import { useEffect, useState } from "react";

import { ApiError, request } from "../api/client";
import { LoginAnswer, LoginCodeAnswer } from "../api/types";
import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { Button, Field, Notice, Paragraph, Screen, Title } from "../ui/components";

const CODE_DIGITS = 8;
/** An email may take a while: sooner, the teacher would only get more codes to choose from. */
export const RESEND_AFTER_MS = 60_000;

type Step = { name: "email" } | { name: "code"; email: string; requestId: string };

/** Asks for a code; gives the secret that it works with, whether or not one was sent. */
async function askForCode(email: string): Promise<string> {
    const answer = await request<LoginCodeAnswer>("POST", "/api/login/code", { body: { email } });
    return answer.requestId;
}

/**
 * Signing in with a code from the email: no password to remember or forget. First the email,
 * then the 8 digits that arrive there.
 */
export default function LoginScreen() {
    const [step, setStep] = useState<Step>({ name: "email" });
    return step.name === "email"
        ? <EmailStep onSent={(email, requestId) =>
            setStep({ name: "code", email, requestId })} />
        : <CodeStep email={step.email} firstRequestId={step.requestId}
            onOtherEmail={() => setStep({ name: "email" })} />;
}

function EmailStep({ onSent }: { onSent: (email: string, requestId: string) => void }) {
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
            onSent(typed, await askForCode(typed));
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

function CodeStep({ email, firstRequestId, onOtherEmail }: {
    email: string;
    firstRequestId: string;
    onOtherEmail: () => void;
}) {
    const { signIn } = useSession();
    // Of the latest request that was answered: only its code works here.
    const [requestId, setRequestId] = useState(firstRequestId);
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
            answer = await request<LoginAnswer>("POST", "/api/login", {
                body: { requestId, code },
            });
        } catch (failure) {
            setError(failure instanceof ApiError && failure.signedOut
                ? "Ο κωδικός δεν ισχύει. Έλεγξε τα ψηφία και ότι είναι αυτός που ζήτησες τελευταίο, "
                    + "ή ζήτα νέο."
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
            setRequestId(await askForCode(email));
            // Digits of the earlier code do not work with the new request.
            setCode("");
            // The server may also send nothing (too many codes today): never promise an email.
            setNotice("Ζητήσαμε νέο κωδικό. Ισχύει μόνο αυτός που ζήτησες τώρα.");
        } catch (failure) {
            // The email may be on its way, but without the answer its code does not work here.
            setError(failure instanceof ApiError && failure.status === 0
                ? "Χάθηκε η σύνδεση. Αν σου έρθει νέος κωδικός, δεν θα δουλέψει. Βάλε τον "
                    + "προηγούμενο, ή ζήτα άλλον σε ένα λεπτό."
                : failureText(failure));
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
