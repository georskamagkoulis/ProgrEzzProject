import { router } from "expo-router";
import { useRef, useState } from "react";

import { ApiError } from "../api/client";
import { useLoadOnFocus } from "../api/hooks";
import { HoursNews, StudentToTell } from "../api/types";
import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { NEEDS_REBUILD_TEXT } from "../ui/ChangesNotice";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";
import { ListRow, Section } from "../ui/inputs";

const PATH = "/api/timetables/active/emails";

/** What became of the last press; read before the lists, which show who is still untold. */
interface Outcome {
    text: string;
    failed: boolean;
}

function outcomeOf(failure: unknown): Outcome {
    if (failure instanceof ApiError
        && (failure.status === 404 || failure.body.code === "CHANGED_MEANWHILE")) {
        return {
            text: "Κάτι άλλαξε στο μεταξύ, και δεν στάλθηκε τίποτα τώρα. Δες ποιοι μένουν και "
                + "δοκίμασε ξανά.",
            failed: true,
        };
    }
    if (!(failure instanceof ApiError) || failure.status === 0 || failure.status >= 500) {
        // A lost answer may hide emails that will leave: never say that none was sent.
        return {
            text: "Δεν ήρθε απάντηση από τον server. Σε όσους φαίνονται ακόμα εδώ δεν "
                + "στάλθηκαν οι ώρες τους.",
            failed: true,
        };
    }
    return { text: failureText(failure), failed: true };
}

function nameText({ fullName, hasLessons }: StudentToTell): string {
    return hasLessons ? fullName : `${fullName}: δεν έχει πια μάθημα`;
}

/**
 * Emails the students their weekly hours, only when the teacher presses the button. Shows
 * first who will get one, and who has not confirmed their address: those the teacher tells.
 */
export default function HoursEmailsScreen() {
    const { call } = useSession();
    const news = useLoadOnFocus<HoursNews>(PATH, { absentIfNotFound: true });
    const [sending, setSending] = useState(false);
    const [outcome, setOutcome] = useState<Outcome>();
    // The lists as they were at the last press: old until any later read replaces them.
    const [pressed, setPressed] = useState<HoursNews>();
    const unread = pressed !== undefined && news.data === pressed;
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    async function send(seen: HoursNews) {
        const { timetableId, needsRebuild, toEmail } = seen;
        if (underway.current) {
            return;
        }
        underway.current = true;
        setSending(true);
        setOutcome(undefined);
        setPressed(seen);
        try {
            await call("POST", PATH,
                { timetableId, needsRebuild, studentIds: toEmail.map(({ id }) => id) });
            setOutcome({ text: "Έγινε. Τα emails φεύγουν σε λίγο.", failed: false });
        } catch (failure) {
            setOutcome(outcomeOf(failure));
        }
        await news.reload();
        underway.current = false;
        setSending(false);
    }

    if (news.absent) {
        return (
            <Screen>
                <Paragraph>Δεν έχεις διαλέξει πρόγραμμα ακόμα.</Paragraph>
                <Button title="Επιλογές προγράμματος" onPress={() => router.push("/build")} />
            </Screen>
        );
    }
    const said = outcome !== undefined
        && (outcome.failed ? <ErrorText>{outcome.text}</ErrorText>
            : <Notice>{outcome.text}</Notice>);
    if (unread && !sending) {
        return (
            <Screen>
                {said}
                <ErrorText>{news.error ?? "Δεν μπόρεσα να ξαναδιαβάσω τη λίστα."}</ErrorText>
                <Button title="Δοκίμασε ξανά" onPress={() => void news.reload()} />
            </Screen>
        );
    }
    if (news.data === undefined) {
        return <Loading error={news.error} onRetry={() => void news.reload()} />;
    }
    const { toEmail, unconfirmed, needsRebuild } = news.data;
    const shown = news.data;
    return (
        <Screen>
            {said}
            {news.error !== undefined && <ErrorText>{news.error}</ErrorText>}
            {needsRebuild && toEmail.length > 0 && <Paragraph>{NEEDS_REBUILD_TEXT}</Paragraph>}
            {toEmail.length === 0
                ? <Paragraph>
                    {unconfirmed.length === 0 ? "Δεν μένει μαθητής να του στείλεις ώρες. Αν "
                        + "κάποιο email δεν μπορέσει να φύγει, ο μαθητής θα ξαναφανεί εδώ."
                        : "Δεν υπάρχει άλλος μαθητής που μπορεί να πάρει email τώρα."}
                </Paragraph>
                : <>
                    <Section title="Θα πάρουν email"
                        hint="Ο καθένας μόνο με τις δικές του ώρες.">
                        {toEmail.map((student) => (
                            <Paragraph key={student.id}>{nameText(student)}</Paragraph>
                        ))}
                    </Section>
                    <Button title="Στείλε τις ώρες" busy={sending}
                        onPress={() => void send(shown)} />
                </>}
            {unconfirmed.length > 0 && (
                <Section title="Δεν θα πάρουν email"
                    hint={"Δεν έχουν επιβεβαιώσει το email τους. Πες τους εσύ την ώρα τους, ή "
                        + "άνοιξέ τους και στείλε τους ξανά το link."}>
                    {unconfirmed.map((student) => (
                        <ListRow key={student.id} text={nameText(student)} action="Άνοιξε"
                            onAction={() => router.push({
                                pathname: "/students/[id]", params: { id: String(student.id) },
                            })} />
                    ))}
                </Section>
            )}
        </Screen>
    );
}
