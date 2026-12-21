import { useState } from "react";
import { Alert, Share } from "react-native";

import { useLoad } from "../api/hooks";
import { FormLink } from "../api/types";
import { useSession } from "../auth/session";
import { apiUrl } from "../config";
import { failureText } from "../texts";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";

/** The address students open; the secret is after the #, which browsers never send. */
export function formAddress(token: string): string {
    return `${apiUrl()}/form#${token}`;
}

/** One form per teacher: open it, send its link to students, close it, or replace it. */
export default function FormLinkScreen() {
    const { call } = useSession();
    const loaded = useLoad<FormLink>("/api/form-link");
    const [link, setLink] = useState<FormLink>();
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string>();
    const [notice, setNotice] = useState<string>();
    const shown = link ?? loaded.data;

    async function change(request: () => Promise<FormLink>, done: string) {
        setBusy(true);
        setError(undefined);
        setNotice(undefined);
        try {
            setLink(await request());
            setNotice(done);
        } catch (failure) {
            setError(failureText(failure));
        } finally {
            setBusy(false);
        }
    }

    async function share(token: string) {
        try {
            await Share.share({
                message: "Συμπλήρωσε τις ώρες που μπορείς για ιδιαίτερα: " + formAddress(token),
            });
        } catch {
            setError("Δεν άνοιξε η κοινοποίηση. Δοκίμασε ξανά.");
        }
    }

    function askForNewLink() {
        Alert.alert("Νέο link για τη φόρμα;",
            "Το παλιό link θα σταματήσει να δουλεύει. Όσοι έχουν ήδη απαντήσει δεν χάνουν "
                + "τίποτα. Χρήσιμο αν το link έφτασε σε όσους δεν έπρεπε.",
            [
                { text: "Όχι", style: "cancel" },
                {
                    text: "Νέο link",
                    onPress: () => void change(
                        () => call<FormLink>("POST", "/api/form-link/renewal"),
                        "Έτοιμο το νέο link. Στείλ' το ξανά στους μαθητές."),
                },
            ]);
    }

    if (shown === undefined) {
        return <Loading error={loaded.error} onRetry={() => void loaded.reload()} />;
    }
    const token = shown.token;
    return (
        <Screen>
            <Paragraph>
                {shown.open
                    ? "Η φόρμα είναι ανοιχτή: οι μαθητές με το link δηλώνουν τις ώρες τους."
                    : "Η φόρμα είναι κλειστή: κανείς δεν μπορεί να τη συμπληρώσει."}
            </Paragraph>
            {notice !== undefined && <Notice>{notice}</Notice>}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {shown.open && token !== null && (
                <Button title="Στείλε το link στους μαθητές" onPress={() => void share(token)} />
            )}
            <Button title={shown.open ? "Κλείσε τη φόρμα" : "Άνοιξε τη φόρμα"} busy={busy}
                secondary={shown.open}
                onPress={() => void change(
                    () => call<FormLink>("PUT", "/api/form-link", { open: !shown.open }),
                    shown.open ? "Η φόρμα έκλεισε." : "Η φόρμα άνοιξε.")} />
            {token !== null && (
                <Button title="Νέο link" secondary onPress={askForNewLink} disabled={busy} />
            )}
        </Screen>
    );
}
