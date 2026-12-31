import { useCallback, useEffect, useRef, useState } from "react";
import { Alert } from "react-native";

import { ApiError } from "../api/client";
import { useSession } from "../auth/session";
import { shareExcel, sharePdf } from "../files/share";
import { failureText } from "../texts";
import { Button, ErrorText } from "./components";

/**
 * Makes a file of the timetable and opens the phone's window to save, print or send it. The PDF
 * is made here, of what the screen shows; the Excel file comes from the server.
 */
export function ExportButton({ name, html, excelPath, disabled }: {
    /** Of the file, without its ending. */
    name: string;
    html: () => string;
    excelPath: string;
    disabled?: boolean;
}) {
    const { download } = useSession();
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string>();
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);
    // A slow answer may come after the teacher left the screen, or even signed out and gave the
    // phone to someone else: no file with names opens then.
    const open = useRef(false);
    const wanted = useCallback(() => open.current, []);
    useEffect(() => {
        open.current = true;
        return () => {
            open.current = false;
        };
    }, []);

    async function make(share: () => Promise<void>) {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setBusy(true);
        setError(undefined);
        try {
            await share();
        } catch (failure) {
            setError(failure instanceof ApiError ? failureText(failure)
                : "Δεν μπόρεσα να φτιάξω το αρχείο. Δοκίμασε ξανά.");
        } finally {
            underway.current = false;
            setBusy(false);
        }
    }

    function ask() {
        // Three buttons at most: Android shows no more.
        Alert.alert("Τι αρχείο θέλεις;",
            "PDF για εκτύπωση, Excel για να το αλλάξεις στον υπολογιστή. Το αρχείο έχει ονόματα "
                + "μαθητών: στείλ' το μόνο σε όποιον πρέπει να τα δει.", [
                { text: "Άκυρο", style: "cancel" },
                { text: "Excel", onPress: () => void make(async () => {
                    const content = await download(excelPath);
                    if (wanted()) {
                        await shareExcel(name, content, wanted);
                    }
                }) },
                { text: "PDF", onPress: () => void make(() => sharePdf(name, html(), wanted)) },
            ], { cancelable: true });
    }

    return (
        <>
            <Button title="Κατέβασε ή στείλε το πρόγραμμα" secondary busy={busy}
                disabled={disabled} onPress={ask} />
            {error !== undefined && <ErrorText>{error}</ErrorText>}
        </>
    );
}
