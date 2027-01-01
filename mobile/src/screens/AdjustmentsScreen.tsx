import { useRef, useState } from "react";
import { AccessibilityInfo, Alert } from "react-native";

import { ApiError } from "../api/client";
import { useLoadOnFocus } from "../api/hooks";
import { AdjustmentList } from "../api/types";
import { useSession } from "../auth/session";
import { failureText, lockText, slotText } from "../texts";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { ListRow, Section } from "../ui/inputs";

const ADJUSTMENTS = "/api/adjustments";

/** What the teacher asked the timetables to keep and to avoid, each with a way to undo it. */
export default function AdjustmentsScreen() {
    const { call } = useSession();
    const adjustments = useLoadOnFocus<AdjustmentList>(ADJUSTMENTS);
    const [error, setError] = useState<string>();
    // The path being removed, to show it on its own line.
    const [removing, setRemoving] = useState<string>();
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    /** What went wrong, or undefined once it is removed. */
    async function sendRemoval(path: string): Promise<string | undefined> {
        try {
            await call("DELETE", path);
            return undefined;
        } catch (failure) {
            // 404: it is gone already, which is what the teacher wants.
            return failure instanceof ApiError && failure.status === 404
                ? undefined : failureText(failure);
        }
    }

    /** The button of one line: busy on the line being removed, disabled on the others. */
    function removal(path: string) {
        return {
            action: "Βγάλε",
            onAction: () => void remove(path),
            busy: removing === path,
            disabled: removing !== undefined,
        };
    }

    async function remove(path: string) {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setRemoving(path);
        setError(undefined);
        const failure = await sendRemoval(path);
        if (failure === undefined) {
            AccessibilityInfo.announceForAccessibility("Βγήκε.");
        } else {
            setError(failure);
        }
        await adjustments.reload();
        underway.current = false;
        setRemoving(undefined);
    }

    function askToRemoveAll() {
        Alert.alert("Να βγουν όλες οι αλλαγές;",
            "Βγαίνουν όσα κρατάς και όσες ώρες δεν θέλεις. Οι «Προτιμήσεις μου» μένουν.", [
                { text: "Όχι", style: "cancel" },
                { text: "Βγάλ' τες όλες", style: "destructive",
                    onPress: () => void remove(ADJUSTMENTS) },
            ]);
    }

    if (adjustments.data === undefined) {
        return <Loading error={adjustments.error} onRetry={() => void adjustments.reload()} />;
    }
    const { locks, forbidden } = adjustments.data;
    const empty = locks.length === 0 && forbidden.length === 0;
    return (
        <Screen>
            <Paragraph>
                {empty
                    ? "Δεν έχεις ζητήσει καμία αλλαγή. Στις «Επιλογές προγράμματος» κάθε μάθημα "
                        + "έχει τα κουμπιά «Κράτα το εδώ» και «Όχι αυτή την ώρα»."
                    : "Ισχύουν σε κάθε νέο πρόγραμμα, μέχρι να τις βγάλεις. Το πρόγραμμα που "
                        + "έχεις τώρα δεν αλλάζει."}
            </Paragraph>
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {error === undefined && adjustments.error !== undefined && (
                <ErrorText>{adjustments.error}</ErrorText>
            )}
            {locks.length > 0 && (
                <Section title="Ζήτησες να μείνουν">
                    {locks.map((lock) => (
                        <ListRow key={lock.id} text={lockText(lock)}
                            {...removal(`${ADJUSTMENTS}/locks/${lock.id}`)} />
                    ))}
                </Section>
            )}
            {forbidden.length > 0 && (
                <Section title="Όχι αυτές τις ώρες">
                    {forbidden.map((time) => (
                        <ListRow key={time.id} text={`${slotText(time)} · ${time.student}`}
                            {...removal(`${ADJUSTMENTS}/forbidden/${time.id}`)} />
                    ))}
                </Section>
            )}
            {!empty && (
                <Button title="Βγάλ' τες όλες" secondary busy={removing === ADJUSTMENTS}
                    disabled={removing !== undefined}
                    onPress={askToRemoveAll} />
            )}
        </Screen>
    );
}
