import { router } from "expo-router";

import { useLoadOnFocus } from "../api/hooks";
import { HoursNews, StudentToTell } from "../api/types";
import { useSendNews } from "../api/useSendNews";
import { NEEDS_REBUILD_TEXT } from "../ui/ChangesNotice";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { Section } from "../ui/inputs";
import { OutcomeText, Unconfirmed, UnreadList } from "../ui/SendNews";

const PATH = "/api/timetables/active/emails";

function nameText({ fullName, hasLessons }: StudentToTell): string {
    return hasLessons ? fullName : `${fullName}: δεν έχει πια μάθημα`;
}

/**
 * Emails the students their weekly hours, only when the teacher presses the button. Shows
 * first who will get one, and who has not confirmed their address: those the teacher tells.
 */
export default function HoursEmailsScreen() {
    const news = useLoadOnFocus<HoursNews>(PATH, { absentIfNotFound: true });
    const { send, sending, outcome, unread } = useSendNews(PATH, news);

    if (news.absent) {
        return (
            <Screen>
                <Paragraph>Δεν έχεις διαλέξει πρόγραμμα ακόμα.</Paragraph>
                <Button title="Επιλογές προγράμματος" onPress={() => router.push("/build")} />
            </Screen>
        );
    }
    if (unread) {
        return <UnreadList outcome={outcome} error={news.error}
            onRetry={() => void news.reload()} />;
    }
    if (news.data === undefined) {
        return <Loading error={news.error} onRetry={() => void news.reload()} />;
    }
    const { timetableId, toEmail, unconfirmed, needsRebuild } = news.data;
    return (
        <Screen>
            <OutcomeText outcome={outcome} />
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
                        onPress={() => void send({
                            timetableId, needsRebuild, studentIds: toEmail.map(({ id }) => id),
                        })} />
                </>}
            <Unconfirmed what="την ώρα τους" students={unconfirmed.map((student) => (
                { id: student.id, text: nameText(student) }))} />
        </Screen>
    );
}
